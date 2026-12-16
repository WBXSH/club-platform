# 启动 minikube 集群并修复离线环境下的镜像问题
# 用法：powershell -ExecutionPolicy Bypass -File .\scripts\k8s-start.ps1
# 说明：
#   1) 基础镜像从 daocloud 拉取，K8s 组件镜像走国内源（--image-mirror-country=cn）
#   2) minikube 每次 start 会把 metrics-server addon 的镜像重置成 image@sha256 形式，
#      而离线预载的镜像没有 repo digest，必须改回纯 tag，否则 HPA 取不到指标
#   3) 节点容器重启后可能丢失已经 load 的应用镜像（Pod 会 ImagePullBackOff），
#      脚本会核对节点镜像并自动补载
#   4) ingress addon 被重新应用后镜像可能变成 digest 引用，脚本会改回预载的纯 tag
#   5) 等应用 Deployment 就绪后，另开两个终端做 port-forward（见脚本末尾提示）

$ErrorActionPreference = 'Stop'

$minikube = (Get-Command minikube -ErrorAction SilentlyContinue).Source
if (-not $minikube) { $minikube = 'E:\tools\minikube-run.exe' }
if (-not (Test-Path $minikube)) { throw '未找到 minikube.exe，请安装或修改脚本路径' }

Write-Host '==> 启动 minikube'
& $minikube start --driver=docker --cpus=4 --memory=4096 `
    --base-image=docker.m.daocloud.io/kicbase/stable:v0.0.51 `
    --image-mirror-country=cn
if ($LASTEXITCODE -ne 0) { throw 'minikube start 失败' }

# minikube 节点容器重启后，之前用 `minikube image load` 导入的应用镜像可能丢失；
# 此时 Pod 会尝试从 Docker Hub 拉取并进入 ImagePullBackOff。启动后先核对并补载。
$neededImages = @(
    'g01-api:v1',
    'g01-api:v2',
    'g01-web:v1',
    'mysql:8.0.36',
    'redis:7-alpine',
    'registry.k8s.io/metrics-server/metrics-server:v0.8.0',
    'registry.k8s.io/ingress-nginx/controller:v1.15.1',
    'registry.k8s.io/ingress-nginx/kube-webhook-certgen:v1.6.9'
)
function Get-CriImageRefs {
    # 以节点实际 CRI 镜像库为准；node.status.images 有时会滞后，不能用来判断镜像是否存在
    $json = & $minikube ssh -- 'sudo crictl images -o json' 2>$null
    if ($LASTEXITCODE -ne 0) { throw '无法从 minikube 节点读取 CRI 镜像列表' }
    $parsed = ($json -join "`n") | ConvertFrom-Json
    return @($parsed.images | ForEach-Object { $_.repoTags } | ForEach-Object { $_ })
}

function Test-ImagePresent {
    param([string]$Image, [string[]]$Refs)
    $candidates = @($Image)
    if ($Image -notmatch '/') { $candidates += "docker.io/library/$Image" }
    foreach ($candidate in $candidates) {
        if ($Refs -contains $candidate) { return $true }
    }
    return $false
}

$presentImages = Get-CriImageRefs
$missingImages = @()
foreach ($image in $neededImages) {
    if (-not (Test-ImagePresent -Image $image -Refs $presentImages)) {
        $missingImages += $image
    }
}
if ($missingImages.Count -gt 0) {
    Write-Host ("==> 节点缺少镜像，重新载入: " + ($missingImages -join ', '))
    foreach ($image in $missingImages) {
        $loaded = $false
        for ($attempt = 1; $attempt -le 3; $attempt++) {
            Write-Host "==> 载入 $image（第 $attempt/3 次）"
            & $minikube image load $image
            if ($LASTEXITCODE -ne 0) { throw "镜像重载命令失败: $image" }
            Start-Sleep -Seconds 3
            $after = Get-CriImageRefs
            if (Test-ImagePresent -Image $image -Refs $after) {
                $loaded = $true
                break
            }
            Write-Host "    CRI 镜像库尚未看到 $image，稍后重试"
        }
        if (-not $loaded) { throw "镜像重载后仍未出现在节点镜像库: $image" }
    }
    Write-Host '==> 镜像已补载并确认；重启 containerd/kubelet 以清除 Kubelet 的旧镜像与拉取退避状态'
    & $minikube ssh -- sudo systemctl restart containerd
    if ($LASTEXITCODE -ne 0) { throw 'containerd 重启失败' }
    Start-Sleep -Seconds 8
    & $minikube ssh -- sudo systemctl restart kubelet
    if ($LASTEXITCODE -ne 0) { throw 'kubelet 重启失败' }
    Start-Sleep -Seconds 10
    Write-Host '==> 重启应用 Pod'
    kubectl -n enterprise-g01 rollout restart deploy/g01-mysql deploy/g01-redis deploy/g01-backend deploy/g01-frontend | Out-Null
    kubectl -n kube-system rollout restart deploy/metrics-server | Out-Null
    kubectl -n ingress-nginx rollout restart deploy/ingress-nginx-controller | Out-Null
} else {
    Write-Host '==> 节点镜像齐全，跳过重载'
}

Write-Host '==> 修正 metrics-server 镜像引用（离线镜像无 digest）'
kubectl -n kube-system set image deploy/metrics-server `
    metrics-server=registry.k8s.io/metrics-server/metrics-server:v0.8.0 | Out-Null
kubectl -n kube-system rollout status deploy/metrics-server --timeout=300s
if ($LASTEXITCODE -ne 0) {
    Write-Host '!! metrics-server 未就绪'
    exit 1
}

# ingress 插件被 minikube 重新 apply 时可能把镜像写成 @sha256；离线预载镜像无 digest，需要改回纯 tag。
$null = kubectl -n ingress-nginx get deploy ingress-nginx-controller 2>$null
if ($LASTEXITCODE -eq 0) {
    $ingressImage = kubectl -n ingress-nginx get deploy ingress-nginx-controller -o jsonpath='{.spec.template.spec.containers[0].image}' 2>$null
    if ($ingressImage -match '@sha256:') {
        Write-Host '==> 修复 ingress-nginx 的 digest 镜像引用'
        kubectl -n ingress-nginx set image deploy/ingress-nginx-controller controller=registry.k8s.io/ingress-nginx/controller:v1.15.1 | Out-Null
        kubectl -n ingress-nginx delete job ingress-nginx-admission-create ingress-nginx-admission-patch --ignore-not-found | Out-Null
        kubectl apply -f (Join-Path $PSScriptRoot '..\k8s\local\ingress-admission-jobs.yaml') | Out-Null
    }
    kubectl -n ingress-nginx rollout status deploy/ingress-nginx-controller --timeout=180s
    if ($LASTEXITCODE -ne 0) {
        Write-Host '!! ingress-nginx-controller 未就绪'
        exit 1
    }
}

Write-Host '==> 等待应用 Deployment 就绪（镜像补载后 kubelet 可能仍在退避期，最多等待 10 分钟）'
foreach ($deployment in @('g01-mysql', 'g01-redis', 'g01-backend', 'g01-frontend')) {
    kubectl -n enterprise-g01 rollout status "deploy/$deployment" --timeout=600s
    if ($LASTEXITCODE -ne 0) {
        Write-Host "!! $deployment 未就绪。镜像已经载入，稍后再次执行 kubectl -n enterprise-g01 get pods 复查。"
        exit 1
    }
}

kubectl get nodes
kubectl -n enterprise-g01 get pods
kubectl -n enterprise-g01 get hpa

Write-Host @'

集群已就绪。访问方式（另开终端）：
  kubectl -n enterprise-g01 port-forward svc/g01-frontend 8083:80
  浏览器打开 http://127.0.0.1:8083

  kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 8082:80
  curl -H "Host: g01.course.local" http://127.0.0.1:8082/api/health
'@
