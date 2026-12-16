#!/usr/bin/env node
/**
 * 由 database/schema.sql、database/seed.sql 生成 k8s/01-configmap.yaml。
 * 这样 MySQL 初始化脚本与仓库里的 SQL 永远一致，不需要手工复制。
 *
 * 用法：node scripts/gen-k8s-configmap.mjs
 */
import { readFileSync, writeFileSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')

function block(file) {
  const text = readFileSync(join(root, 'database', file), 'utf8').replace(/\r\n/g, '\n')
  // 每行缩进 6 个空格，满足 YAML 块标量的缩进要求
  const indented = text
    .split('\n')
    .map((line) => (line.length ? '      ' + line : ''))
    .join('\n')
  return indented
}

const schema = block('schema.sql')
const seed = block('seed.sql')

const yaml = `# 由 scripts/gen-k8s-configmap.mjs 从 database/*.sql 自动生成，请勿手改
apiVersion: v1
kind: ConfigMap
metadata:
  name: g01-config
  namespace: enterprise-g01
  labels:
    project: g01
data:
  DB_HOST: g01-mysql
  DB_PORT: "3306"
  DB_NAME: ctts_g01
  REDIS_HOST: g01-redis
  REDIS_PORT: "6379"
  SPRING_PROFILES_ACTIVE: prod
  JWT_EXPIRE_HOURS: "24"
  APPLY_LIMIT: "5000"
  START_AHEAD_HOURS: "24"
  TZ: Asia/Shanghai
---
# MySQL 首次初始化脚本：挂载到 /docker-entrypoint-initdb.d
apiVersion: v1
kind: ConfigMap
metadata:
  name: g01-mysql-init
  namespace: enterprise-g01
  labels:
    project: g01
data:
  01-schema.sql: |-
${schema}
  02-seed.sql: |-
${seed}
`

writeFileSync(join(root, 'k8s', '01-configmap.yaml'), yaml, 'utf8')
console.log('已生成 k8s/01-configmap.yaml')
console.log('  01-schema.sql 行数:', schema.split('\n').length)
console.log('  02-seed.sql   行数:', seed.split('\n').length)
