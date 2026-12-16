# 启动宿主机 MinIO（票据对象存储）
# 背景：本机 Docker Hub 拉不到 minio/minio 镜像，compose 里 minio 服务已放到 minio profile 下，
# 默认由宿主机 minio.exe 在 9000 端口提供 S3 兼容存储，backend 通过 host.docker.internal:9000 访问。
# 用法：pwsh -File .\scripts\start-minio.ps1

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $root '.env'
$exe = 'D:\Minio\minio.exe'
$data = 'D:\Minio\data'

if (-not (Test-Path $envFile)) { throw "未找到 $envFile" }
if (-not (Test-Path $exe)) { throw "未找到 $exe，请修改脚本里的 minio.exe 路径" }

$cfg = @{}
Get-Content $envFile | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') {
        $cfg[$matches[1]] = $matches[2].Trim().Trim('"').Trim("'")
    }
}

$listening = Get-NetTCPConnection -LocalPort 9000 -State Listen -ErrorAction SilentlyContinue
if ($listening) {
    Write-Host 'MinIO 已在 9000 端口运行，跳过启动'
} else {
    $env:MINIO_ROOT_USER = $cfg['MINIO_ACCESS_KEY']
    $env:MINIO_ROOT_PASSWORD = $cfg['MINIO_SECRET_KEY']
    $proc = Start-Process -FilePath $exe -ArgumentList 'server', $data, '--address', ':9000', '--console-address', ':9001' -WindowStyle Hidden -PassThru
    Write-Host "MinIO 已启动，PID=$($proc.Id)，控制台 http://localhost:9001"
}

for ($i = 0; $i -lt 30; $i++) {
    try {
        $r = Invoke-WebRequest -Uri 'http://127.0.0.1:9000/minio/health/live' -UseBasicParsing -TimeoutSec 2
        if ($r.StatusCode -eq 200) { Write-Host 'MinIO 健康检查通过'; exit 0 }
    } catch { Start-Sleep -Seconds 1 }
}
throw 'MinIO 启动后 30 秒内未通过健康检查'
