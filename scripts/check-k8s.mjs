#!/usr/bin/env node
/**
 * k8s 清单本地校验器
 *
 * 说明：本机没有可用集群（kubectl 无 context），`kubectl apply --dry-run=client`
 * 也无法完成类型校验（kubectl 需要 API server 做 resource mapping）。
 * 因此这里用 YAML 解析 + 交叉断言，把任务书 §8.4「自检硬指标」逐条落成可执行检查。
 *
 * 用法：node scripts/check-k8s.mjs
 */
import { readFileSync, readdirSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { createRequire } from 'node:module'

const requireFromFrontend = createRequire(new URL('../frontend/package.json', import.meta.url))
const YAML = requireFromFrontend('yaml')

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const k8sDir = join(root, 'k8s')
const NS = 'enterprise-g01'

const results = []
function check(name, ok, detail) {
  results.push({ name, ok, detail: detail || '' })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${detail ? ' | ' + detail : ''}`)
}

// ---------- 解析 ----------
const files = readdirSync(k8sDir).filter((f) => f.endsWith('.yaml')).sort()
const docs = []
const parseErrors = []
for (const file of files) {
  try {
    const parsed = YAML.parseAllDocuments(readFileSync(join(k8sDir, file), 'utf8'))
    for (const doc of parsed) {
      if (doc.errors && doc.errors.length) {
        parseErrors.push(`${file}: ${doc.errors[0].message}`)
        continue
      }
      const data = doc.toJS()
      if (data) docs.push({ file, ...data })
    }
  } catch (e) {
    parseErrors.push(`${file}: ${e.message}`)
  }
}

check('YAML 全部可解析', parseErrors.length === 0, parseErrors.join('; ') || `${docs.length} 个对象`)
check(
  '文件数符合要求（11 个清单文件，含 10-redis.yaml）',
  files.length === 11,
  files.join(', ')
)

const by = (kind, name) => docs.find((d) => d.kind === kind && (!name || d.metadata?.name === name))

// ---------- 必备资源 ----------
const required = [
  ['Namespace', 'enterprise-g01'],
  ['ConfigMap', 'g01-config'],
  ['ConfigMap', 'g01-mysql-init'],
  ['Secret', 'g01-secret'],
  ['PersistentVolume', 'g01-mysql-pv'],
  ['PersistentVolumeClaim', 'g01-mysql-pvc'],
  ['Deployment', 'g01-mysql'],
  ['Deployment', 'g01-backend'],
  ['Deployment', 'g01-frontend'],
  ['Deployment', 'g01-minio'],
  ['Service', 'g01-mysql'],
  ['Service', 'g01-backend'],
  ['Service', 'g01-frontend'],
  ['Service', 'g01-minio'],
  ['PersistentVolumeClaim', 'g01-minio-pvc'],
  ['Ingress', 'g01-ingress'],
  ['HorizontalPodAutoscaler', 'g01-backend-hpa']
]
const missing = required.filter(([k, n]) => !by(k, n))
check('9 类资源齐全（17 个对象）', missing.length === 0, missing.map((m) => m.join('/')).join(', ') || 'all present')

// ---------- namespace 归属 ----------
const clusterScoped = new Set(['Namespace', 'PersistentVolume'])
const badNs = docs
  .filter((d) => !clusterScoped.has(d.kind))
  .filter((d) => d.metadata?.namespace !== NS)
  .map((d) => `${d.kind}/${d.metadata?.name}`)
check(`命名空间资源均带 namespace=${NS}`, badNs.length === 0, badNs.join(', '))

const pv = by('PersistentVolume', 'g01-mysql-pv')
check('PV 不写 namespace（集群级资源）', pv && !pv.metadata?.namespace)

// ---------- 标签一致性 ----------
for (const name of ['g01-mysql', 'g01-backend', 'g01-frontend', 'g01-minio']) {
  const dep = by('Deployment', name)
  const sel = dep?.spec?.selector?.matchLabels || {}
  const labels = dep?.spec?.template?.metadata?.labels || {}
  const ok = Object.entries(sel).every(([k, v]) => labels[k] === v)
  check(`${name} selector.matchLabels 与 Pod labels 一致`, ok, JSON.stringify(labels))
}

// ---------- Service 端口与 Pod 标签 ----------
for (const [svcName, port, containerName] of [
  ['g01-mysql', 3306, 'g01-mysql'],
  ['g01-backend', 8080, 'g01-backend'],
  ['g01-frontend', 80, 'g01-frontend'],
  ['g01-minio', 9000, 'g01-minio']
]) {
  const svc = by('Service', svcName)
  const dep = by('Deployment', containerName)
  const selOk = Object.entries(svc?.spec?.selector || {}).every(
    ([k, v]) => (dep?.spec?.template?.metadata?.labels || {})[k] === v
  )
  const sp = svc?.spec?.ports?.[0]
  const containerPort = dep?.spec?.template?.spec?.containers?.[0]?.ports?.[0]?.containerPort
  check(
    `${svcName} Service 选择器与端口正确`,
    selOk && sp?.port === port && sp?.targetPort === port && containerPort === port,
    `port=${sp?.port} targetPort=${sp?.targetPort} containerPort=${containerPort}`
  )
}

// ---------- MySQL 关键约束 ----------
const mysqlDep = by('Deployment', 'g01-mysql')
check('MySQL 单副本 + Recreate 策略', mysqlDep?.spec?.replicas === 1 && mysqlDep?.spec?.strategy?.type === 'Recreate')
const mysqlMounts = mysqlDep?.spec?.template?.spec?.containers?.[0]?.volumeMounts || []
check(
  'MySQL 挂载 PVC 与 initdb ConfigMap',
  mysqlMounts.some((m) => m.mountPath === '/var/lib/mysql') &&
    mysqlMounts.some((m) => m.mountPath === '/docker-entrypoint-initdb.d')
)

// ---------- Backend 关键约束 ----------
const beDep = by('Deployment', 'g01-backend')
const beContainer = beDep?.spec?.template?.spec?.containers?.[0]
const cfg = by('ConfigMap', 'g01-config')
check('Backend 2 副本', beDep?.spec?.replicas === 2)
check('Backend DB_HOST 使用 Service DNS g01-mysql', cfg?.data?.DB_HOST === 'g01-mysql', cfg?.data?.DB_HOST)
const beEnv = Object.fromEntries((beContainer?.env || []).map((e) => [e.name, e.value]))
check(
  'Backend MINIO_ENDPOINT 指向 Service DNS g01-minio',
  beEnv.MINIO_ENDPOINT === 'http://g01-minio:9000',
  beEnv.MINIO_ENDPOINT
)
const minioDep = by('Deployment', 'g01-minio')
const minioMounts = minioDep?.spec?.template?.spec?.containers?.[0]?.volumeMounts || []
check(
  'MinIO 单副本 + PVC 挂载 /data',
  minioDep?.spec?.replicas === 1 &&
    minioMounts.some((m) => m.mountPath === '/data') &&
    !!by('PersistentVolumeClaim', 'g01-minio-pvc')
)
check(
  'Backend 同时配置 readinessProbe 与 livenessProbe',
  !!beContainer?.readinessProbe && !!beContainer?.livenessProbe,
  `readiness=${beContainer?.readinessProbe?.httpGet?.path} liveness=${beContainer?.livenessProbe?.httpGet?.path}`
)
check(
  'Backend 探针路径为 /api/health',
  beContainer?.readinessProbe?.httpGet?.path === '/api/health' &&
    beContainer?.livenessProbe?.httpGet?.path === '/api/health'
)
check(
  'Backend 配置 requests 与 limits（HPA 分母）',
  beContainer?.resources?.requests?.cpu && beContainer?.resources?.limits?.cpu,
  `requests=${JSON.stringify(beContainer?.resources?.requests)} limits=${JSON.stringify(beContainer?.resources?.limits)}`
)

// ---------- Frontend 关键约束 ----------
const feDep = by('Deployment', 'g01-frontend')
const feContainer = feDep?.spec?.template?.spec?.containers?.[0]
check('Frontend 2 副本', feDep?.spec?.replicas === 2)
check(
  'Frontend 同时配置 readinessProbe 与 livenessProbe',
  !!feContainer?.readinessProbe && !!feContainer?.livenessProbe
)

// ---------- 镜像标签 ----------
const images = docs
  .flatMap((d) =>
    (d.spec?.template?.spec?.containers || []).map((c) => c.image)
  )
  .filter(Boolean)
const latest = images.filter((img) => img.endsWith(':latest') || !img.includes(':'))
check('镜像均带版本标签，无 latest', latest.length === 0, images.join(', '))
check(
  '镜像 tag 为 g01-web:v1 / g01-api:v1',
  images.includes('g01-web:v1') && images.includes('g01-api:v1'),
  images.join(', ')
)

// ---------- 敏感信息 ----------
const secretYaml = readFileSync(join(k8sDir, '02-secret.example.yaml'), 'utf8')
check('Secret 文件仅为 change_me 示例值', /change_me/.test(secretYaml))
const plaintext = docs
  .filter((d) => d.kind === 'Deployment')
  .flatMap((d) => d.spec.template.spec.containers?.[0]?.env || [])
  .filter((e) => e.value && /(password|secret|pwd)/i.test(e.name))
check('Deployment 中密码类环境变量走 secretKeyRef', plaintext.length === 0, plaintext.map((e) => e.name).join(', '))

// ---------- Ingress 顺序 ----------
const paths = by('Ingress', 'g01-ingress')?.spec?.rules?.[0]?.http?.paths || []
check(
  'Ingress /api 在 / 之前且 host 正确',
  paths[0]?.path === '/api' &&
    paths[1]?.path === '/' &&
    by('Ingress', 'g01-ingress')?.spec?.rules?.[0]?.host === 'g01.course.local',
  paths.map((p) => `${p.path}->${p.backend?.service?.name}`).join(' , ')
)

// ---------- HPA ----------
const hpa = by('HorizontalPodAutoscaler', 'g01-backend-hpa')
check(
  'HPA min2/max4/CPU60% 且指向 g01-backend',
  hpa?.spec?.minReplicas === 2 &&
    hpa?.spec?.maxReplicas === 4 &&
    hpa?.spec?.metrics?.[0]?.resource?.target?.averageUtilization === 60 &&
    hpa?.spec?.scaleTargetRef?.name === 'g01-backend'
)

// ---------- PV/PVC ----------
const pvc = by('PersistentVolumeClaim', 'g01-mysql-pvc')
check(
  'PV/PVC 5Gi + RWO + g01-local + Retain',
  pv?.spec?.capacity?.storage === '5Gi' &&
    pv?.spec?.accessModes?.includes('ReadWriteOnce') &&
    pv?.spec?.storageClassName === 'g01-local' &&
    pv?.spec?.persistentVolumeReclaimPolicy === 'Retain' &&
    pvc?.spec?.accessModes?.includes('ReadWriteOnce')
)

// ---------- initdb 脚本 ----------
const initCm = by('ConfigMap', 'g01-mysql-init')
const schemaSql = initCm?.data?.['01-schema.sql'] || ''
const seedSql = initCm?.data?.['02-seed.sql'] || ''
check(
  'g01-mysql-init 内含完整 schema 与 seed',
  schemaSql.includes('CREATE TABLE `activity`') &&
    seedSql.includes('INSERT INTO `activity`') &&
    seedSql.includes('SETTLED'),
  `schema ${schemaSql.split('\n').length} 行 / seed ${seedSql.split('\n').length} 行`
)

// ---------- 汇总 ----------
const passed = results.filter((r) => r.ok).length
console.log('')
console.log(`=== k8s 清单校验：${passed}/${results.length} 通过 ===`)
if (passed !== results.length) {
  process.exitCode = 1
}
