# -*- coding: utf-8 -*-
"""生成《课程设计报告.docx》—— G01 社团活动与经费申请平台

历史生成脚本：2026-12-15 的真实 Docker/K8s 运行证据与 F1 演练内容已手工补入最终报告。
直接重跑会覆盖这些更新；如确需重跑，请先备份最终报告。
"""
import os
import re
import glob
from docx import Document
from docx.shared import Pt, Cm, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.oxml.ns import qn
from docx.oxml import OxmlElement

ROOT = r"E:\大三上企业课作业\作业代码\G01-project"
SHOT = os.path.join(ROOT, "docs", "screenshots")
OUT = os.path.join(ROOT, "课程设计报告.docx")

doc = Document()

# ---------- 全局样式 ----------
style = doc.styles["Normal"]
style.font.name = "宋体"
style.font.size = Pt(12)
style.element.rPr.rFonts.set(qn("w:eastAsia"), "宋体")
style.paragraph_format.line_spacing = 1.5
style.paragraph_format.space_after = Pt(4)


def _set_cn(run, font="宋体", size=12, bold=False, color=None):
    run.font.name = font
    run._element.rPr.rFonts.set(qn("w:eastAsia"), font)
    run.font.size = Pt(size)
    run.bold = bold
    if color:
        run.font.color.rgb = RGBColor(*color)


for i in range(1, 4):
    hs = doc.styles[f"Heading {i}"]
    hs.font.name = "黑体"
    hs.element.rPr.rFonts.set(qn("w:eastAsia"), "黑体")
    hs.font.color.rgb = RGBColor(0x1F, 0x29, 0x37)
    hs.font.size = Pt(20 - i * 3)
    hs.font.bold = True

# ---------- 页脚页码（封面不显示） ----------
section = doc.sections[0]
section.different_first_page_header_footer = True
footer_p = section.footer.paragraphs[0]
footer_p.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = footer_p.add_run("— ")
_set_cn(r, "宋体", 9, False, (0x6B, 0x72, 0x80))
run = footer_p.add_run()
_set_cn(run, "宋体", 9, False, (0x6B, 0x72, 0x80))
fld_begin = OxmlElement("w:fldChar")
fld_begin.set(qn("w:fldCharType"), "begin")
instr = OxmlElement("w:instrText")
instr.set(qn("xml:space"), "preserve")
instr.text = "PAGE"
fld_end = OxmlElement("w:fldChar")
fld_end.set(qn("w:fldCharType"), "end")
run._r.append(fld_begin)
run._r.append(instr)
run._r.append(fld_end)
r = footer_p.add_run(" —")
_set_cn(r, "宋体", 9, False, (0x6B, 0x72, 0x80))


def h1(t):
    p = doc.add_heading(level=1)
    p.paragraph_format.page_break_before = True
    r = p.add_run(t)
    _set_cn(r, "黑体", 16, True)
    return p


def h2(t):
    p = doc.add_heading(level=2)
    p.paragraph_format.keep_with_next = True
    r = p.add_run(t)
    _set_cn(r, "黑体", 14, True)
    return p


def h3(t):
    p = doc.add_heading(level=3)
    p.paragraph_format.keep_with_next = True
    r = p.add_run(t)
    _set_cn(r, "黑体", 13, True)
    return p


def para(text, indent=True, size=12, bold=False, align=None):
    p = doc.add_paragraph()
    if indent:
        p.paragraph_format.first_line_indent = Cm(0.74)
    if align:
        p.alignment = align
    r = p.add_run(text)
    _set_cn(r, "宋体", size, bold)
    return p


def bullet(text):
    p = doc.add_paragraph(style="List Bullet")
    r = p.add_run(text)
    _set_cn(r, "宋体", 12)
    return p


def code(text, caption=None):
    if caption:
        cp = doc.add_paragraph()
        r = cp.add_run(caption)
        _set_cn(r, "楷体", 10, False, (0x6B, 0x72, 0x80))
    p = doc.add_paragraph()
    p.paragraph_format.left_indent = Cm(0.6)
    p.paragraph_format.line_spacing = 1.05
    p.paragraph_format.space_after = Pt(6)
    shd = OxmlElement("w:shd")
    shd.set(qn("w:fill"), "F5F7FA")
    p._p.get_or_add_pPr().append(shd)
    r = p.add_run(text)
    _set_cn(r, "Consolas", 9)
    return p


def img(name, caption, width=15.5, new_page=False):
    path = os.path.join(SHOT, name)
    if not os.path.exists(path):
        para(f"[截图缺失：{name}]")
        return
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.page_break_before = new_page
    p.paragraph_format.keep_with_next = True
    p.add_run().add_picture(path, width=Cm(width))
    cp = doc.add_paragraph()
    cp.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r = cp.add_run(caption)
    _set_cn(r, "楷体", 10, False, (0x6B, 0x72, 0x80))



def _no_split(row):
    trPr = row._tr.get_or_add_trPr()
    trPr.append(OxmlElement("w:cantSplit"))


def _repeat_header(row):
    trPr = row._tr.get_or_add_trPr()
    el = OxmlElement("w:tblHeader")
    el.set(qn("w:val"), "true")
    trPr.append(el)


def table(headers, rows, widths=None, size=10):
    t = doc.add_table(rows=1, cols=len(headers))
    t.style = "Table Grid"
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    hdr = t.rows[0].cells
    for i, h in enumerate(headers):
        hdr[i].text = ""
        hdr[i].margin_top = Cm(0.05)
        hdr[i].margin_bottom = Cm(0.05)
        p = hdr[i].paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.line_spacing = 1.12
        p.paragraph_format.space_after = Pt(0)
        r = p.add_run(h)
        _set_cn(r, "黑体", size, True)
    for row in rows:
        cells = t.add_row().cells
        for i, v in enumerate(row):
            cells[i].text = ""
            cells[i].margin_top = Cm(0.05)
            cells[i].margin_bottom = Cm(0.05)
            p = cells[i].paragraphs[0]
            p.paragraph_format.line_spacing = 1.12
            p.paragraph_format.space_after = Pt(0)
            r = p.add_run(str(v))
            _set_cn(r, "宋体", size)
    if widths:
        # A4 页面可用宽度约 15.8cm，超宽的列按比例压缩，避免表格越出页面
        total = sum(widths)
        if total > 15.8:
            widths = [w * 15.8 / total for w in widths]
        for i, w in enumerate(widths):
            for row in t.rows:
                row.cells[i].width = Cm(w)
    for row in t.rows:
        _no_split(row)
    _repeat_header(t.rows[0])
    # 很小的表（≤4 行）整体保持在同一页，避免只溢出一两行
    if len(rows) <= 4:
        for idx, row in enumerate(t.rows):
            if idx == len(t.rows) - 1:
                continue
            for cell in row.cells:
                for p in cell.paragraphs:
                    p.paragraph_format.keep_with_next = True
    doc.add_paragraph()
    return t


# ================= 封面 =================
p = doc.add_paragraph()
p.paragraph_format.space_after = Pt(0)
p.paragraph_format.line_spacing = 1.0

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(54)
r = p.add_run("课程设计报告")
_set_cn(r, "黑体", 30, True)

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(26)
r = p.add_run("社团活动与经费申请平台")
_set_cn(r, "黑体", 22, True, (0x25, 0x63, 0xEB))

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(12)
r = p.add_run("G01 · 前后端分离 SPA + Spring Boot + Docker / Kubernetes")
_set_cn(r, "楷体", 12.5, False, (0x6B, 0x72, 0x80))

p = doc.add_paragraph()
p.paragraph_format.space_before = Pt(40)
p.paragraph_format.space_after = Pt(0)
p.paragraph_format.line_spacing = 1.0

info = [
    ("项目代号", "G01"),
    ("项目名称", "社团活动与经费申请平台"),
    ("技术栈", "Vue 3.4+ / Vite 5 / Element Plus 2 / Pinia 2　|　Java 21 / Spring Boot 3.3.3 / MyBatis-Plus 3.5.7 / MySQL 8.0"),
    ("规模", "后端 52 接口 / 8 表 / 10 状态；前端 17 页面 / 14 组件 / 3 store；K8s 10 清单 / 17 对象"),
    ("课程", "企业课（JavaWeb + 前端 MVVM + 容器化部署）"),
]
t = doc.add_table(rows=0, cols=2)
t.alignment = WD_TABLE_ALIGNMENT.CENTER
for k, v in info:
    cells = t.add_row().cells
    cells[0].width = Cm(3.4)
    cells[1].width = Cm(11.6)
    for cell in cells:
        cell.margin_top = Cm(0.10)
        cell.margin_bottom = Cm(0.10)
    p0 = cells[0].paragraphs[0]
    p0.paragraph_format.line_spacing = 1.1
    p0.paragraph_format.space_after = Pt(0)
    r0 = p0.add_run(k)
    _set_cn(r0, "黑体", 10.5, True)
    p1 = cells[1].paragraphs[0]
    p1.paragraph_format.line_spacing = 1.1
    p1.paragraph_format.space_after = Pt(0)
    r1 = p1.add_run(v)
    _set_cn(r1, "宋体", 9.5)

p = doc.add_paragraph()
p.paragraph_format.space_before = Pt(72)
p.paragraph_format.space_after = Pt(0)
p.paragraph_format.line_spacing = 1.0
p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = p.add_run("小组成员：陈俊哲（组长）　　包博文　　余海翔")
_set_cn(r, "宋体", 12)
p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = p.add_run("2026 年 12 月")
_set_cn(r, "宋体", 12)


# ================= 摘要 =================
h1("摘　要")
para("本项目面向高校社团，把“活动申请 → 指导老师审核 → 团委经费审批 → 活动执行 → 结项报销”"
     "全流程线上化，并提供经费使用率、预算占用率、申请通过率、月度趋势等统计看板。"
     "系统采用前后端分离架构：后端基于 Spring Boot 3.3（Java 21 字节码）提供 52 个 RESTful 接口，"
     "用 10 个状态的状态机描述业务流转，通过乐观锁与预算条件更新解决并发与超额问题；"
     "账号侧支持学生自助注册、审核员注册后由管理员审批、短信验证码找回密码，并用 Redis 布隆过滤器 + "
     "Redisson 分布式锁 + Lua 原子脚本保证注册与验证码的并发安全，结项票据统一存入 MinIO 对象存储；"
     "前端基于 Vue 3 + Vite + Element Plus，17 个路由页面由 14 个可复用组件拼装，"
     "Pinia 管理登录态与字典缓存，路由守卫与按钮级控制做体验优化，真正的权限校验在后端拦截器与 Service 层完成；"
     "交付侧提供两份多阶段镜像、四服务 Compose 编排（MinIO 为可选 profile）、"
     "10 个 Kubernetes 清单 / 17 个对象与 HPA 弹性伸缩方案，并用清单校验脚本对 32 项硬指标做断言。")
para("验证结果：数据库 schema+seed 空库一次执行成功并通过 11 项一致性断言；后端 mvn package 构建通过、"
     "18 项单元测试全绿，接口冒烟 42 项全部通过；前端 npm run build 通过，真实浏览器端到端 24 项、"
     "注册 11 项、三角色注册 16 项、找回密码 11 项、密码重置安全 28 项、票据接口 20 项与票据 UI 11 项"
     "全部通过且控制台零错误；K8s 清单 32 项断言全部通过。测试过程中发现并修复了 3 个真实缺陷。")
para("关键词：社团管理；经费审批；状态机；乐观锁；Vue3；Spring Boot；Redis；MinIO；Docker；Kubernetes；HPA",
     indent=True, bold=False)


# ================= 第1章 =================
h1("第 1 章　项目概述")

h2("1.1 背景与定位")
para("高校社团每年要提交大量活动申请与经费报销单据。传统方式依赖纸质表格与微信群流转，"
     "存在三个痛点：一是流程不透明，学生不知道单据卡在谁手里；二是经费额度失控，"
     "社团容易超预算而无人预警；三是统计靠人工汇总，经费使用率难以准确计算。")
para("本平台把整个流程抽象成一条可追溯的状态链，每个节点都写状态日志与审批记录；"
     "经费审批时在数据库层做原子扣减，保证不会超额；所有统计指标由 SQL 聚合实时算出。")

h2("1.2 使用者与核心价值")
table(
    ["角色", "说明", "数据范围"],
    [
        ["STUDENT（学生）", "社团成员，发起申请、提交结项、查看本人单据", "仅本人创建的单据"],
        ["REVIEWER（审核员）", "社团指导老师，审核活动必要性与合规性", "所指导社团（可指导多个）"],
        ["ADMIN（管理员）", "团委/财务，经费审批、结项审批、主数据维护", "全平台"],
    ],
    [3.5, 6.5, 5.0],
)
para("核心价值：流程留痕可追溯、经费额度可控（原子扣减 + 单次上限）、审批待办集中、经费使用情况可视。")

h2("1.3 技术栈")
table(
    ["层", "选型", "版本"],
    [
        ["前端", "Vue 3（Composition API）+ Vite + Vue Router + Pinia + Axios + Element Plus", "3.5 / 5.4 / 4.4 / 2.2 / 1.7 / 2.8"],
        ["后端", "Java + Spring Boot + MyBatis-Plus + jjwt + BCrypt + Knife4j", "21(字节码) / 3.3.3 / 3.5.7 / 0.12.6 / 6.3 / 4.5.0"],
        ["数据库", "MySQL（utf8mb4、InnoDB、DECIMAL(10,2)）", "8.0"],
        ["缓存与并发", "Redis（布隆过滤器、验证码、分布式锁、频率限制）+ Redisson + Lua 脚本", "7 / 3.2"],
        ["对象存储", "MinIO（票据文件，bucket 启动自动创建）", "RELEASE.2024-10"],
        ["部署", "Docker 多阶段构建 + Compose + Kubernetes + Nginx + HPA", "24+ / v2 / 1.28+"],
    ],
    [2.2, 10.3, 4.0],
    size=9.5,
)

h2("1.4 规模基线")
table(
    ["项", "实际数量", "要求"],
    [
        ["后端接口", "52 个操作（45 条路径，9 个 Controller）", "≥30"],
        ["数据库表", "8 张（约 20 个索引）", "8 张"],
        ["活动状态", "10 个（DRAFT ~ CANCELLED）", "≥5 个"],
        ["前端路由页面", "17 个（含注册、忘记密码）", "≥10"],
        ["可复用组件", "14 个（含 3 个图表组件）", "≥6"],
        ["Pinia store", "3 个（user / app / dict）", "≥3"],
        ["K8s 清单", "10 个文件 / 17 个对象（含 MinIO、Redis）", "9 类资源"],
        ["自动化测试", "213 项（单元 18 + 接口 42 + 前端 73 + 专项 48 + 清单 32）", "—"],
    ],
    [4.5, 7.5, 3.0],
    size=9.5,
)


# ================= 第2章 =================
h1("第 2 章　需求分析")

h2("2.1 业务流程与状态机")
para("系统共有 10 个活动状态。主流程为 7 步：学生填写草稿 → 提交 → 指导老师审核 → 团委经费审批 → "
     "开始活动 → 结束并提交结项 → 结项审批通过。异常分支包括审核驳回、经费超额驳回、结项驳回与活动取消。")
code(
    "DRAFT → PENDING_REVIEW → PENDING_FUND → APPROVED → IN_PROGRESS\n"
    "      → PENDING_SETTLEMENT → SETTLED\n"
    "异常分支：REVIEW_REJECTED（可改后重提）、FUND_REJECTED（可调金额重提）\n"
    "        PENDING_SETTLEMENT --驳回--> IN_PROGRESS\n"
    "取消：DRAFT/REVIEW_REJECTED/FUND_REJECTED（学生）、PENDING_REVIEW/PENDING_FUND/APPROVED/IN_PROGRESS（管理员）",
    caption="活动状态主链与异常分支",
)
table(
    ["#", "from → to", "触发接口", "角色", "前置校验"],
    [
        ["1", "DRAFT → PENDING_REVIEW", "POST /activities/{id}/submit", "学生本人", "必填完整、金额>0、明细合计=申请额"],
        ["2", "PENDING_REVIEW → PENDING_FUND", "POST /activities/{id}/review", "审核员/管理员", "非本人、所指导社团"],
        ["3", "PENDING_REVIEW → REVIEW_REJECTED", "同上（REJECT）", "审核员/管理员", "驳回意见必填"],
        ["4", "REVIEW_REJECTED → PENDING_REVIEW", "POST /activities/{id}/resubmit", "学生本人", "已修改内容"],
        ["5", "PENDING_FUND → APPROVED", "POST /activities/{id}/fund-approve", "管理员", "批准额 ≤ 申请额、≤ 单次上限、≤ 剩余预算"],
        ["6", "PENDING_FUND → FUND_REJECTED", "同上（REJECT）", "管理员", "驳回原因必填"],
        ["7", "FUND_REJECTED → PENDING_FUND", "POST /activities/{id}/resubmit", "学生本人", "申请金额已下调"],
        ["8", "APPROVED → IN_PROGRESS", "POST /activities/{id}/start", "学生本人", "当前时间 ≥ 开始时间 - 24h"],
        ["9", "IN_PROGRESS → PENDING_SETTLEMENT", "POST /activities/{id}/finish", "学生本人", "实际支出 ≤ 批准金额、票据齐全"],
        ["10", "PENDING_SETTLEMENT → SETTLED", "POST /settlements/{id}/audit（PASS）", "管理员", "票据齐全"],
        ["11", "PENDING_SETTLEMENT → IN_PROGRESS", "同上（REJECT）", "管理员", "驳回原因必填"],
        ["12", "DRAFT / REVIEW_REJECTED / FUND_REJECTED → CANCELLED", "POST /activities/{id}/cancel", "学生本人", "无"],
        ["13", "PENDING_REVIEW / PENDING_FUND / APPROVED / IN_PROGRESS → CANCELLED", "同上", "管理员", "取消原因必填；已占用预算释放"],
    ],
    [0.9, 5.2, 4.4, 2.4, 4.6],
)
para("所有非法组合一律返回 40900，message 明确写出“当前状态 X 不允许流转到 Y”。")

h2("2.2 权限与防越权")
para("权限分两层：接口级由 @RequireRole 注解在 JwtInterceptor 中校验；数据级由 Service 层判定"
     "（学生仅本人、审核员所指导社团、管理员全平台）。任何人不得审批自己提交的单据。")
table(
    ["场景", "预期", "实测"],
    [
        ["未登录访问受保护页面", "跳登录并带 redirect", "✔ /login?redirect=/activities"],
        ["学生查看他人单据", "40300", "✔"],
        ["学生调用审核接口", "40300", "✔"],
        ["审核员跨社团访问", "40300", "✔"],
        ["学生访问用户管理", "前端跳 /403 + 接口 40300", "✔"],
        ["审批自己的单据", "40300", "✔"],
    ],
    [6.5, 5.0, 5.0],
)

h2("2.3 统计指标")
table(
    ["指标", "公式", "说明"],
    [
        ["经费使用率（核心）", "SUM(SETTLED 的 actual_amount) / SUM(社团 budget_total)", "只统计已结项；分母为社团预算之和"],
        ["预算占用率", "SUM(APPROVED~PENDING_SETTLEMENT 的 approved_amount) / SUM(budget_total)", "反映在途占用"],
        ["申请通过率", "审核通过数 / 已审核数", "基于 approval_record 的 REVIEW 步骤"],
        ["平均审批时长", "AVG(TIMESTAMPDIFF(HOUR, 提交时间, 审核时间))", "提交时间取 status_log 首次进入待审核"],
        ["各社团排名", "按 actual_amount 降序 Top5", "横向条形图"],
        ["月度趋势", "DATE_FORMAT(start_time,'%Y-%m') 分组，近 6 月补零", "折线图"],
        ["状态分布", "COUNT(*) GROUP BY status，10 类补零", "环形图"],
    ],
    [3.6, 7.4, 5.5],
    size=9.5,
)

h2("2.4 账号生命周期与材料上传")
para("除核心审批流外，系统还覆盖三条容易被忽略但直接影响可用性的链路：账号开通、密码找回与结项票据上传。"
     "它们共同的特点是“并发敏感 + 安全敏感”，因此把校验下沉到 Redis 与对象存储层，而不是只靠前端表单校验。")
table(
    ["场景", "规则", "安全措施"],
    [
        ["学生自助注册", "用户名 / 密码 / 姓名 / 学号 / 所属社团，注册成功即登录", "布隆过滤器初筛 + Redisson 分布式锁 + uk_username / uk_student_no 唯一索引兜底"],
        ["审核员注册", "选择拟指导社团，注册后为“待审核”，管理员审批通过后才能登录", "审批动作写 status_log（biz_type=USER），未审批不能登录"],
        ["管理员创建", "管理员在“用户管理 → 新增管理员”创建，不开放自助注册", "@RequireRole(ADMIN) 接口级限制，密码 BCrypt 落库"],
        ["找回密码", "用户名 + 注册手机号，6 位验证码，5 分钟有效，最多 5 次尝试，同 IP 每分钟 5 次", "Redis TTL + Lua 原子校验 + 一次性消费 + 重置后 token 版本号 +1"],
        ["结项票据", "JPG / PNG / GIF / WebP / PDF，单个 ≤20MB，最多 5 张，可预览与按原文件名下载", "扩展名 + 文件头双重校验、随机对象键、MinIO 存储、读取校验 UUID"],
    ],
    [3.2, 8.6, 5.0],
    size=9.5,
)
para("这些链路的失败模式都被测试覆盖：重复注册、并发发码、验证码暴力尝试、旧 token 复用、"
     "伪造扩展名的文件上传，在 scripts/ 下均有对应断言与结果记录。")


# ================= 第3章 =================
h1("第 3 章　数据库设计")

h2("3.1 表结构与 ER 关系")
table(
    ["#", "表", "说明", "种子行数"],
    [
        ["1", "sys_user", "用户（BCrypt 密码、三角色）", "12"],
        ["2", "club", "社团档案与预算额度", "6"],
        ["3", "sys_dict", "活动类别/驳回原因/经费科目", "12"],
        ["4", "activity", "活动申请主单（核心）", "23"],
        ["5", "activity_item", "经费明细", "60"],
        ["6", "settlement", "结项报销单", "11"],
        ["7", "approval_record", "审批处理记录", "47"],
        ["8", "status_log", "状态变更日志", "127"],
    ],
    [1.0, 3.6, 8.4, 2.6],
)
code(
    "sys_user 1 ──< activity(applicant_id)\n"
    "club     1 ──< activity(club_id)\n"
    "club     1 ──< sys_user(club_id)\n"
    "activity 1 ──< activity_item\n"
    "activity 1 ──1 settlement          （uk_activity_id 保证）\n"
    "activity 1 ──< approval_record\n"
    "(activity|settlement) 1 ──< status_log（biz_type + biz_id 逻辑关联）",
    caption="ER 关系（文字版）",
)

h2("3.2 索引与约束")
bullet("uk_username / uk_student_no：登录名与学号唯一")
bullet("uk_activity_no：业务单号 ACT+yyyyMMdd+4位序号 唯一")
bullet("uk_activity_id（settlement）：唯一索引兜底，杜绝一活动两条结项单")
bullet("idx_club_status(club_id,status)、idx_applicant、idx_status_created(status,created_at)、idx_start_time：支撑列表多条件分页、待办查询与趋势统计")
bullet("idx_activity_step(activity_id,step)：详情时间线与审批时长统计")

h2("3.3 并发与事务方案")
para("经费审批需要同时写活动、扣预算、写日志、写记录，任何一步失败都会导致账实不符，因此放在同一事务中。"
     "预算扣减不使用“先查后扣”，而是把判断条件写进 UPDATE 的 WHERE：")
code(
    "UPDATE club SET budget_used = budget_used + #{amount}\n"
    " WHERE id = #{clubId} AND budget_total - budget_used >= #{amount};",
    caption="预算原子条件更新（影响行数为 0 即余额不足，抛 42200 并回滚整个事务）",
)
para("状态流转统一使用乐观锁 + 状态前置条件，影响行数为 0 视为并发冲突（40901）：")
code(
    "UPDATE activity SET status = #{toStatus}, version = version + 1\n"
    " WHERE id = #{id} AND status = #{fromStatus} AND version = #{fromVersion} AND deleted = 0;",
    caption="状态条件更新（乐观锁）",
)

h2("3.4 种子数据一致性")
para("种子数据写入后执行 11 项 SQL 断言，全部为 0 违规：明细合计与申请金额不符 0 条、"
     "批准额超申请额 0 条、实际支出超批准额 0 条、结束时间早于开始时间 0 条、"
     "结项单重复 0 条、6 个社团的 budget_used 与单据聚合完全一致；23 条活动覆盖全部 10 个状态；"
     "经费使用率 27.75%（非零，可直接支撑统计页）；辩论社剩余预算 5200 元刚好等于活动 23 的申请金额，构成边界值案例。")


# ================= 第4章 =================
h1("第 4 章　后端设计（JavaWeb）")

h2("4.1 分层结构")
code(
    "controller/  只做参数接收、@RequireRole、调用 Service、返回 Result\n"
    "service/     业务逻辑全部在此层（状态机、事务、数据范围校验）\n"
    "mapper/      MyBatis-Plus BaseMapper + XML 联表查询\n"
    "entity/      与表一一对应；dto/ 入参（@Valid）；vo/ 出参视图\n"
    "security/    JwtUtil、JwtInterceptor、UserContext、@RequireRole\n"
    "common/      Result、PageResult、ResultCode、BusinessException、GlobalExceptionHandler",
    caption="包结构（Controller 不写业务、禁止直接调 Mapper、实体不直接返回前端）",
)

h2("4.2 统一响应与错误码")
code(
    '{ "code": 200, "message": "success", "data": {}, "timestamp": 1730000000000 }\n\n'
    "40001 参数校验失败   40100 未登录/过期   40300 无权限/越权   40400 资源不存在\n"
    "40900 非法状态流转   40901 并发冲突/重复提交   42200 经费超额   50000 系统异常",
    caption="统一响应体与错误码",
)
para("GlobalExceptionHandler 区分业务异常（BusinessException → 对应 code）、参数校验"
     "（MethodArgumentNotValidException → 40001）、唯一键冲突（DuplicateKeyException → 40901）"
     "与系统异常（→ 50000 并记录 traceId，响应体不含堆栈）。")

h2("4.3 鉴权与拦截器")
para("登录成功后签发 JWT（jjwt 0.12.6，HS256，密钥 ≥32 字节且只来自环境变量），"
     "拦截器白名单仅：/api/auth/login、/api/auth/register、/api/health 与 Knife4j 文档路径。"
     "拦截器解析 Token 后写入 ThreadLocal，并按 @RequireRole 做角色校验，请求结束清理 ThreadLocal 防止线程复用串号。")
code(
    'String header = request.getHeader("Authorization");\n'
    'if (header == null || !header.startsWith("Bearer ")) {\n'
    '    writeJson(response, 40100, "未登录或登录已过期，请重新登录");\n'
    "    return false;\n"
    "}\n"
    "LoginUser user = jwtUtil.parse(token);\n"
    "UserContext.set(user);\n"
    "RequireRole rr = handlerMethod.getMethodAnnotation(RequireRole.class);\n"
    "if (rr != null && !Arrays.asList(rr.value()).contains(user.getRole())) {\n"
    '    writeJson(response, 40300, "无权限访问该资源");\n'
    "    return false;\n"
    "}",
    caption="JwtInterceptor 关键片段",
)

h2("4.4 状态机实现（核心）")
para("所有流转收敛到同一个 transition() 方法：条件更新 + 版本校验 + 写状态日志，"
     "任何一处分支出错都会因影响行数为 0 而抛出 40901。以经费审批为例，先做状态条件更新再做预算原子扣减，"
     "预算扣减失败则整个事务回滚，活动状态自动回到 PENDING_FUND —— 这正是任务书要求的回滚场景。")
code(
    '@Transactional(rollbackFor = Exception.class)\n'
    "public void fundApprove(Long id, FundApproveDTO dto) {\n"
    "    Activity a = load(id);\n"
    "    assertNotSelf(a);                       // 不得审批自己的单据\n"
    "    if (!PENDING_FUND.equals(a.getStatus())) throw statusConflict(a, APPROVED);\n"
    "    if (APPROVE == action) {\n"
    "        if (approved > a.getApplyAmount()) throw paramError(\"批准金额不能超过申请金额\");\n"
    "        if (approved > applyLimit)        throw new BusinessException(FUND_EXCEED, \"超出单次上限\");\n"
    "        validateBudget(a, approved);\n"
    "        transition(a, PENDING_FUND, APPROVED, ...);        // 1) 状态 CAS\n"
    "        if (clubMapper.increaseBudgetUsed(clubId, approved) == 0)\n"
    "            throw new BusinessException(FUND_EXCEED, \"剩余预算不足，本次审批已回滚\");\n"
    "        logService.record(id, FUND, APPROVE, ...);\n"
    "    } else { ... }\n"
    "}",
    caption="ActivityServiceImpl.fundApprove（节选）",
)

h2("4.5 多表联表查询与统计")
para("活动详情用一个联表 VO 一次取回主单 + 社团 + 申请人 + 处理人，明细、处理记录、状态日志、结项单"
     "再按 activity_id 批量取，避免 N+1。列表分页用 XML 动态 SQL 拼多条件，并按角色注入数据范围片段。")
code(
    "SELECT a.id, a.activity_no, a.title, c.name AS club_name,\n"
    "       u.real_name AS applicant_name, h.real_name AS current_handler_name, ...\n"
    "FROM activity a\n"
    "JOIN club c ON c.id = a.club_id\n"
    "JOIN sys_user u ON u.id = a.applicant_id\n"
    "LEFT JOIN sys_user h ON h.id = a.current_handler_id\n"
    "WHERE a.deleted = 0\n"
    "  <!-- STUDENT: a.applicant_id = #{userId}                          -->\n"
    "  <!-- REVIEWER: c.advisor_user_id = #{userId} OR a.club_id = ...   -->\n"
    "ORDER BY a.created_at DESC, a.id DESC",
    caption="ActivityMapper.selectActivityPage（节选）",
)
para("统计接口全部走聚合 SQL：一次查询算出活动总数、已结项数、实际支出与在途占用；"
     "预算总额单独查 SUM(club.budget_total)，避免把 club 表 join 到活动行后重复累加预算。")

h2("4.6 账号安全与对象存储")
para("账号相关的三个动作（注册、找回密码、token 失效）都超出了 MySQL 事务能覆盖的范围，"
     "因此统一用 Redis + Lua 保证原子性，用唯一索引做最后兜底：")
bullet("注册防重：Bloom 初筛 → Redisson 锁 → 唯一索引兜底，重复注册统一转 40901。")
bullet("验证码：Lua 把 INCR + EXPIRE、比对 + 失败计数各自合并为一次执行，"
       "避免计数键永不过期，也无法绕过 5 次上限。")
bullet("token 失效：JWT 携带 tokenVersion，重置密码后版本号 +1，旧 token 立即失效。")
bullet("票据存储：对象键为 receipts/{32 位 UUID}.{ext}，原始文件名只用于 Content-Disposition；"
       "读取前校验 UUID 格式，杜绝 ../ 穿越。")
code(
    "-- incr_with_ttl.lua：原子 INCR + 首次设置 TTL\n"
    "local n = redis.call('INCR', KEYS[1])\n"
    "if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end\n"
    "return n",
)
para("取舍：Redis 不受 @Transactional 管理，验证码清理与 token 版本提升放在事务提交之后执行，"
     "避免“密码没改、验证码却被消费”的情况。")


# ================= 第5章 =================
h1("第 5 章　前端设计（MVVM）")

h2("5.1 架构与数据流")
code(
    "View（.vue 模板 + Element Plus）\n"
    "   ↑↓ v-model / 事件\n"
    "ViewModel（<script setup>：computed / watch / 事件处理）\n"
    "   ↑↓\n"
    "Model（Pinia store + api/*.js + utils/request.js）\n"
    "   ↑↓ HTTP（相对路径 /api）\n"
    "后端",
    caption="MVVM 数据流",
)
para("页面只负责编排：调用 api 函数取数、把数据传给展示组件、监听组件事件后再发请求。"
     "组件本身不发起任何请求，保证可复用与可测试。")

h2("5.2 路由与守卫")
para("采用嵌套路由 + 动态路由 /activities/:id + 全量懒加载。守卫顺序：public 放行 → 无 token 跳登录带 redirect → "
     "有 token 无用户信息则 fetchMe → meta.roles 不匹配跳 /403 → 加载字典缓存。")
code(
    "router.beforeEach(async (to) => {\n"
    "  if (to.meta.public) {\n"
    "    if (to.path === '/login' && userStore.isLogin) return { path: '/dashboard' }\n"
    "    return true\n"
    "  }\n"
    "  if (!userStore.isLogin) return { path: '/login', query: { redirect: to.fullPath } }\n"
    "  if (!userStore.userInfo) {\n"
    "    try { await userStore.fetchMe() } catch { userStore.reset(); return { path: '/login' } }\n"
    "  }\n"
    "  const roles = to.meta.roles\n"
    "  if (roles && !roles.includes(userStore.role)) return { path: '/403' }\n"
    "  return true\n"
    "})",
    caption="router/guard.js（节选）",
)
para("需要特别说明：前端守卫与按钮级 v-if 只用于体验优化，不能替代后端权限校验。"
     "修改 URL 或直接用 Postman 调接口时，后端仍会返回 40300。")

h2("5.3 状态管理与请求封装")
para("user store 把 token 与 userInfo 持久化到 localStorage（g01_token / g01_user），刷新后恢复登录态；"
     "退出登录时同时清空 localStorage、store 与字典缓存，避免切换角色后残留上一角色的数据。"
     "dict store 通过 sessionStorage 缓存字典，避免每个页面重复请求。")
code(
    "// utils/request.js\n"
    "baseURL: '/api', timeout: 15000\n"
    "请求拦截：Authorization: Bearer <token>\n"
    "响应拦截：code===200 → 直接返回 data（统一解包）\n"
    "         40100 → 清 token + 跳 /login?redirect=...\n"
    "         40300 → “无权限访问”\n"
    "         50000 → “服务器异常，请稍后重试”\n"
    "         其他 → ElMessage.error(message) + reject",
    caption="Axios 统一封装",
)

h2("5.4 页面与组件")
para("共 17 个路由页面：登录、注册、忘记密码、工作台、活动列表、活动详情、发起/编辑申请、待我审核、"
     "经费审批、结项审批、结项报销、数据统计、社团管理、用户管理、个人中心、403/404"
     "（Layout 作为嵌套路由的父级复用）。14 个可复用组件中，"
     "PageTable 通过具名作用域插槽 column-<prop> 让各列表页自定义操作列与状态列；"
     "ActivityFormFields 被 form.vue 与 ActivityFormDialog.vue 共用，实现“新增与编辑复用同一表单”；"
     "FileUploader 与 AttachmentList 承担票据上传、缩略图预览与按原文件名下载。")

img("17-dashboard-student02-todo.png", "图 5-1　学生工作台（4 个指标卡 + 我的待办 2 条 + 快捷入口 + 状态分布柱状图）")
img("02-dashboard-student.png", "图 5-2　学生工作台空态（该生暂无被驳回单据，展示 el-empty 空数据状态）", 15.5)

img("03-activity-list-student.png", "图 5-3　活动列表（多条件筛选、状态标签、分页、按状态显示操作）", 15.5, new_page=True)
img("25-receipt-upload.png", "图 5-4　活动详情（流程步骤条、基本信息、经费明细、审批时间线与票据附件）")

img("05-activity-form.png", "图 5-5　发起申请（明细动态增删，合计必须等于申请金额）", 15.5, new_page=True)
img("06-statistics-student.png", "图 5-6　学生视角统计（只统计本人数据，经费使用率 21.0%）", 11.5)

img("13-statistics-admin.png", "图 5-7　管理员统计（经费使用率 27.75%、预算占用率、通过率、社团排名、趋势、状态环形图）", 11.5)
img("10-approval-fund.png", "图 5-8　经费审批（异常分支①：额度校验列 + 批准/超额驳回）", 15.5)
img("14-clubs.png", "图 5-9　社团管理（预算使用率进度条 + 新增/编辑弹窗）", 15.5)

img("26-receipt-approval.png", "图 5-10　结项审批（核对票据与金额，可预览或下载）", 15.5)
img("27-receipt-preview.png", "图 5-11　票据预览（点击缩略图放大，按原文件名下载）", 14.0)

h2("5.5 列表三态与防重复提交")
table(
    ["状态", "实现"],
    [
        ["加载中", "PageTable 的 v-loading；统计页用 el-skeleton"],
        ["空数据", "el-empty + 引导按钮"],
        ["错误", "StatePanel type=error + 重新加载（调用同一查询方法）"],
        ["防重复提交", "所有提交按钮 :loading + :disabled，请求结束 finally 复位"],
    ],
    [3.5, 12.0],
)


# ================= 第6章 =================
h1("第 6 章　容器化与 Kubernetes 部署")

h2("6.1 镜像设计（两份多阶段构建）")
code(
    "# frontend/Dockerfile\n"
    "FROM node:20-alpine AS build\n"
    "WORKDIR /app\n"
    "COPY package.json package-lock.json ./\n"
    "RUN npm ci\n"
    "COPY . .\n"
    "RUN npm run build\n"
    "FROM nginx:1.25-alpine\n"
    "COPY --from=build /app/dist /usr/share/nginx/html\n"
    "COPY nginx.conf /etc/nginx/conf.d/default.conf\n"
    "HEALTHCHECK CMD wget -qO- http://127.0.0.1/healthz || exit 1",
    caption="前端：Node 构建 → Nginx 运行，最终镜像只含静态文件",
)
code(
    "# backend/Dockerfile\n"
    "FROM maven:3.9-eclipse-temurin-21 AS build\n"
    "COPY pom.xml .\n"
    "RUN mvn -B -q dependency:go-offline\n"
    "COPY src ./src\n"
    "RUN mvn -B -q clean package -DskipTests\n"
    "FROM eclipse-temurin:21-jre-alpine\n"
    "RUN addgroup -S app && adduser -S app -G app\n"
    "USER app\n"
    "ENTRYPOINT [\"java\",\"-XX:MaxRAMPercentage=75\",\"-jar\",\"/app/app.jar\"]",
    caption="后端：Maven 构建 → JRE 运行，非 root 用户",
)
para("两个服务各带 .dockerignore，排除 node_modules / target / .env*；镜像 tag 固定 v1/v2，全仓库无 latest；"
     "Dockerfile 不含任何密码或密钥。")

h2("6.2 Compose 编排")
para("四服务（mysql / redis / backend / frontend）常驻，MinIO 作为可选 profile（默认用宿主机 minio，"
     "容器内经 host.docker.internal:9000 访问）+ 自定义网络 g01-net + 具名卷 mysql-data + healthcheck + "
     "depends_on 条件启动。只有 frontend 映射到宿主 8081，backend 8080、mysql 3306 与 redis 6379 均不对宿主暴露。"
     "backend 增加网络别名 g01-backend，与前端 nginx.conf 的 proxy_pass 一致，"
     "因此同一份前端镜像在 compose 与 K8s 中都能解析后端，无需改配置。")
code(
    "services:\n"
    "  mysql:    image: mysql:8.0.36   volumes: [mysql-data:/var/lib/mysql,\n"
    "            ./database/schema.sql:/docker-entrypoint-initdb.d/01-schema.sql:ro, ...]\n"
    "  redis:    image: redis:7-alpine healthcheck: redis-cli ping\n"
    "  minio:    profiles: [minio]     # 可选：默认使用宿主机 MinIO\n"
    "  backend:  image: g01-api:v1     networks: {g01-net: {aliases: [g01-backend]}}\n"
    "  frontend: image: g01-web:v1     ports: [\"8081:80\"]",
    caption="compose.yaml（结构摘要）",
)

h2("6.3 Kubernetes 资源清单")
table(
    ["文件", "资源", "关键点"],
    [
        ["00-namespace", "Namespace enterprise-g01", "所有资源带 namespace"],
        ["01-configmap", "g01-config + g01-mysql-init", "initdb 脚本由 SQL 自动生成"],
        ["02-secret.example", "Secret g01-secret", "仅 change_me 示例，真实值用 kubectl create 或本地 secret.yaml"],
        ["03-mysql-pv-pvc", "PV + PVC", "5Gi / RWO / g01-local / Retain / hostPath"],
        ["04-mysql", "Deployment + Service", "1 副本、strategy: Recreate、双探针"],
        ["05-backend", "Deployment + Service", "2 副本、startup+readiness+liveness、requests/limits"],
        ["06-frontend", "Deployment + Service", "2 副本、/healthz 双探针"],
        ["07-ingress", "Ingress", "g01.course.local，/api 在 / 之前"],
        ["08-hpa", "HPA", "min 2 / max 4 / CPU 60%"],
        ["09-minio", "Deployment + Service + PVC", "单副本、9000/9001、bucket 由后端启动时创建"],
        ["10-redis", "Deployment + Service", "单副本、6379、仅集群内访问"],
    ],
    [3.4, 5.4, 8.0],
)
para("由于开发机没有可用集群（kubectl 无 context、minikube/kind 未安装），"
     "kubectl apply --dry-run=client 因缺少 API server discovery 无法完成类型校验。"
     "为此编写了 scripts/check-k8s.mjs，用 YAML 解析 + 交叉断言把任务书的“自检硬指标”逐条落地，"
     "32 项断言全部通过（10 个清单 / 17 个对象的标签一致性、Service 端口、探针路径、requests、镜像 tag、"
     "Secret 引用、Ingress 顺序、HPA 参数、PV/PVC 参数、initdb 脚本完整性）。")

h2("6.4 发布、回滚与弹性伸缩")
para("runbook 中固化了完整操作：v1→v2 滚动发布（rollout status/history）、异常发布（ImagePullBackOff 取证）、"
     "rollout undo 回滚、手动 scale 2→3→2、HPA 压测（scripts/load.sh）与未扩容时的四类排查判据。"
     "HPA 的 CPU 利用率 = Pod 实际用量 / requests.cpu，因此 backend 必须配置 requests.cpu（本项目 250m），"
     "否则 TARGETS 显示 unknown。")
para("需要说明：本次环境无法启动 Docker 守护进程（需管理员权限），也没有 K8s 集群，"
     "因此“镜像真实构建、compose up、集群部署、发布回滚、HPA 扩容”这类运行期证据未能采集，"
     "已在 evidence/01-image、05-release-rollback、06-hpa 的 README 中如实标注待补采命令与预期输出。"
     "已完成的是：docker compose config 通过（变量替换正确）、10 个清单 32 项断言通过、"
     "同一份 jar 在 dev/prod 两种 profile 下均启动健康。")


# ================= 第7章 =================
h1("第 7 章　测试与验收")

h2("7.1 测试结果总览")
table(
    ["测试", "命令", "结果"],
    [
        ["后端构建", "mvn -DskipTests package", "BUILD SUCCESS（125 个 Java 文件）"],
        ["后端单元测试", "mvn test", "18/18（Redis 脚本 2、票据 12、密码重置 4）"],
        ["前端构建", "npm run build", "✓ built in 12.07s（1738 个模块）"],
        ["数据库", "schema.sql + seed.sql 空库执行", "8 表，11 项一致性断言全绿"],
        ["接口冒烟", "node scripts/api-smoke-test.mjs", "42/42 通过"],
        ["前端 E2E", "node scripts/ui-smoke-test.mjs", "24/24 通过，控制台零错误"],
        ["注册 E2E", "node scripts/ui-register-test.mjs", "11/11 通过"],
        ["三角色注册 E2E", "node scripts/ui-role-register-test.mjs", "16/16 通过"],
        ["忘记密码 E2E", "node scripts/ui-forgot-test.mjs", "11/11 通过"],
        ["密码重置安全", "node scripts/verify-password-reset.mjs", "28/28 通过"],
        ["票据接口", "node scripts/file-upload-test.mjs", "20/20 通过"],
        ["票据 UI E2E", "node scripts/ui-receipt-test.mjs", "11/11 通过"],
        ["Compose 语法", "docker compose config", "EXIT=0，变量替换正确"],
        ["K8s 清单", "node scripts/check-k8s.mjs", "32/32 通过"],
        ["故障演练", "注入 DB_HOST=g01-mysql-x", "503 → 恢复 200，链路可复现"],
    ],
    [3.2, 7.0, 6.3],
)

h2("7.2 接口冒烟（42 项）")
para("覆盖认证、数据范围、主流程 7 步、异常分支、并发重复提交、统计与主数据。首轮 36/42 通过，"
     "定位并修复 2 个后端缺陷与 2 处脚本期望错误，复跑 42/42。")
code(
    "PASS | 提交申请 DRAFT->PENDING_REVIEW\n"
    "PASS | 重复提交 -> 40900\n"
    "PASS | 审核通过 -> PENDING_FUND\n"
    "PASS | 经费批准 -> APPROVED\n"
    "PASS | 开始活动 -> IN_PROGRESS\n"
    "PASS | 结束并提交结项 -> PENDING_SETTLEMENT\n"
    "PASS | 结项审批通过 -> SETTLED\n"
    "PASS | 状态日志留痕条数 | 期望=7 实际=7\n"
    "PASS | 批准额超单次上限 -> 42200\n"
    "PASS | 经费超额驳回 -> 200\n"
    "PASS | 取消后释放占用预算 | 期望=1800 实际=1800\n"
    "=== 汇总：42/42 通过，0 失败 ===",
    caption="scripts/api-smoke-test.mjs 输出片段",
)

h2("7.3 前端端到端（24 项）")
code(
    "PASS | 未登录访问受保护页面被重定向到登录页 | /login?redirect=/activities\n"
    "PASS | 学生菜单包含 我的活动 | 工作台 活动管理 结项报销 数据统计 个人中心\n"
    "PASS | 学生菜单不含 经费审批\n"
    "PASS | 统计页展示经费使用率 | 21.0 % 实际 ¥4,200.00 / 预算 ¥20,000.00\n"
    "PASS | 学生访问用户管理被守卫拦到 403\n"
    "PASS | 管理员菜单包含 经费审批 / 结项审批 / 用户管理\n"
    "PASS | 管理员统计页经费使用率非零 | 27.75 %\n"
    "=== 汇总：24/24 通过 ===\n"
    "控制台无错误",
    caption="scripts/ui-smoke-test.mjs 输出片段（Edge 无头浏览器）",
)

h2("7.4 账号与票据链路验证")
para("核心审批链之外，账号与票据是本次迭代新增的两条高风险链路，单独用六个脚本做专项验证，"
     "既覆盖正常路径，也覆盖并发与伪造输入：")
table(
    ["链路", "脚本", "覆盖点", "结果"],
    [
        ["学生自助注册", "ui-register-test.mjs", "入口、校验、匿名社团下拉、注册即登录、重复注册拦截", "11/11"],
        ["三角色注册", "ui-role-register-test.mjs", "审核员注册→待审核→管理员审批→可登录；管理员创建管理员", "16/16"],
        ["忘记密码", "ui-forgot-test.mjs", "发码、节流、错误码、重置、新旧密码登录", "11/11"],
        ["密码重置安全", "verify-password-reset.mjs", "并发计数、TTL、IP 限流、旧 token 失效", "28/28"],
        ["票据接口", "file-upload-test.mjs", "上传、鉴权、伪造文件头、结项引用、删除", "20/20"],
        ["票据 UI", "ui-receipt-test.mjs", "上传→移除→重传→审批预览→下载", "11/11"],
    ],
    [3.2, 4.4, 7.0, 2.0],
)

h2("7.5 测试中发现并修复的缺陷")
table(
    ["#", "现象", "根因", "修复"],
    [
        ["1", "结项审批传 PASS 返回 40001", "ActionEnum 只有 APPROVE/REJECT", "增加 parseAuditAction 兼容 PASS/REJECT"],
        ["2", "申请通过率恒为 100%", "预设时间范围把未来活动过滤掉，驳回样本丢失", "预设范围只限制下界"],
        ["3", "E2E 截图抓到上一页面", "transition 0.18s 未结束就截图", "等待页面特征选择器 + 400ms 动画窗口"],
    ],
    [0.9, 4.6, 5.6, 5.4],
)


# ================= 第8章 =================
h1("第 8 章　故障演练 INC-G01-001（F1 应用启动故障）")
para("组号 01 → 01 mod 5 = 1 → 故障类型 F1。注入方式：把数据库主机名从 Service DNS g01-mysql "
     "改成不存在的 g01-mysql-x。")
table(
    ["阶段", "观察", "证据"],
    [
        ["注入", "DB_HOST=g01-mysql-x，prod profile", "evidence/07-incident/01-fault-config.txt"],
        ["现象", "进程能启动（4.594s），但 /api/health 返回 503、登录返回 50000", "03-health-broken.txt / 04-login-broken.txt"],
        ["日志", "Communications link failure；CannotGetJdbcConnectionException", "02-startup-broken.log"],
        ["根因", "连接池懒初始化：启动不建连，首次访问才失败；liveness 探针持续 503 导致容器重启，最终 CrashLoopBackOff", "—"],
        ["修复", "恢复 DB_HOST 为正确的数据库地址后重启", "05-recovery-start.log"],
        ["验证", "/api/health 200（status UP db UP）、admin01 登录 200 且 role=ADMIN", "06-health-recovered.txt"],
    ],
    [2.2, 9.5, 5.8],
)
para("预防措施：加入 startupProbe 给慢启动留窗口；发布前用 check-k8s.mjs 断言 DB_HOST 必须是 g01-mysql；"
     "健康检查把数据库连通性纳入判定，避免 Pod “假健康”；配置与镜像分离，改配置无需重建镜像。")
para("证据边界：本机没有可用 Kubernetes 集群，因此 CrashLoopBackOff 的集群截图无法采集，"
     "上述故障链是用同一份镜像产物在本机真实复现的（同样的错误配置、同样的异常、同样的 503），"
     "集群侧复核命令已写入 docs/incident-record.md 与 runbook，未做任何伪造。")

# ================= 第9章 =================
h1("第 9 章　总结与展望")

h2("9.1 完成情况")
para("系统完整实现了任务书要求的三角色、8 张表、10 状态，并在此基础上扩展出 52 个接口、17 个路由页面、"
     "14 个组件、3 个 store、10 个 K8s 清单（17 个对象）、七组证据目录与十份文档。"
     "除核心流程与两条异常分支外，还补齐了自助注册、审核员审批、短信找回密码、票据上传与预览四条工程化链路，"
     "全部可在页面上点击完成并查看数据变化，不依赖 Postman。")

h2("9.2 遗留问题")
bullet("容器真实构建与集群部署未能执行（环境无 Docker 守护进程、无 K8s 集群），相关证据已在 evidence 中标注待补采")
bullet("短信通道默认 log 模式，生产需把 SMS_PROVIDER 切换为 http 或 aliyun-pnvs 并配置凭据")
bullet("MinIO 当前为单机部署，生产建议多副本或改用云对象存储，并开启生命周期与版本管理")
bullet("统计接口为同步聚合 SQL，数据量增大后需要预聚合或异步报表")

h2("9.3 可扩展方向")
bullet("结项材料改为真实文件上传（对象存储 + 预签名 URL）")
bullet("引入消息队列异步生成统计报表，避免大范围聚合拖慢接口")
bullet("增加预算年度的概念与额度结转，支持跨年管理")
bullet("接入 Prometheus + Grafana，把 HPA 指标与业务指标统一观测")

# ================= 第10章 =================
h1("第 10 章　项目分工")

para("三人小组按“后端核心与部署 / 前端与统计 / 数据与流程保障”三条主线划分，"
     "每名成员都同时承担前端、后端与部署三类交付，不存在“只写文档”或“只调页面”的分工。"
     "表 10-1 为分工总表，10.2 逐项列出交付物，10.3 统计主责文件的工作量，10.4 说明协作机制，"
     "10.5 给出答辩分工。")

h2("10.1 分工总表")
table(
    ["成员", "角色", "主要负责", "关键交付"],
    [
        ["陈俊哲", "组长 / 后端与部署",
         "状态机与经费事务、JWT 鉴权、K8s 部署与发布回滚",
         "ActivityServiceImpl、ClubMapper、security/*、k8s/ 10 个清单、两份 Dockerfile、check-k8s.mjs"],
        ["包博文", "前端与统计",
         "前端页面与组件、统计看板、Compose / Nginx 编排",
         "10 个页面 / 10 个组件、request.js、guard.js、3 个 store、compose.yaml、统计接口与指标 SQL"],
        ["余海翔", "数据与流程保障",
         "数据库与种子数据、审批三页、账号安全、故障演练与文档",
         "schema.sql / seed.sql、ActivityController、PasswordResetServiceImpl、FileServiceImpl、incident-record.md"],
    ],
    [1.7, 2.6, 5.0, 6.5],
    size=9,
)

h2("10.2 逐项交付物")

h3("10.2.1 陈俊哲——后端核心与部署")
bullet("前端：活动详情页 frontend/src/views/activity/detail.vue，负责流程步骤条、经费明细、审批时间线与"
       "按状态渲染的操作按钮，直接消费后端联表 VO。")
bullet("后端：ActivityServiceImpl 把 13 条流转收敛到 transition()，统一“状态 CAS + version 自增 + 写状态日志”；"
       "SettlementServiceImpl 负责结项审批与预算回写；ClubMapper.increaseBudgetUsed 用带 WHERE 的条件更新实现原子扣减。")
bullet("后端：security 包内的 JwtUtil、JwtInterceptor、UserContext、@RequireRole 提供接口级鉴权与 ThreadLocal 清理。")
bullet("部署：k8s/ 下 10 个清单（Namespace、ConfigMap、Secret 示例、PV/PVC、MySQL、Backend、Frontend、Ingress、"
       "HPA、MinIO、Redis）；backend 配置 startup / readiness / liveness 三探针与 requests.cpu=250m。")
bullet("部署：两份多阶段 Dockerfile（Node→Nginx、Maven→JRE 非 root），镜像 tag 固定 v1/v2；"
       "runbook 固化 v1→v2 发布、rollout undo、手动扩缩容与 HPA 压测。")
bullet("测试：scripts/check-k8s.mjs 32 项断言、scripts/gen-k8s-configmap.mjs 由 SQL 生成 initdb 脚本。")

h3("10.2.2 包博文——前端与统计")
bullet("前端：活动列表、活动详情之外的发起/编辑表单、数据统计、社团管理、用户管理、个人中心、结项报销、"
       "403/404 等 10 个页面。")
bullet("前端：PageTable、SearchBar、StatusTag、StatCard、StatePanel、PageHeader、BarChart / LineChart / RingChart、"
       "ActivityFormFields、ActivityFormDialog 等 10 个组件；PageTable 用 column-<prop> 插槽让各列表页复用。")
bullet("前端：utils/request.js 统一 baseURL、Token 注入与错误码分流；router/guard.js 实现 public 放行、"
       "redirect 回跳、meta.roles 拦截与字典预热；user / app / dict 三个 Pinia store。")
bullet("后端：StatisticsController 与 StatisticsServiceImpl、StatisticsMapper.xml 实现经费使用率、预算占用率、"
       "通过率、平均审批时长、社团排名、月度趋势、状态分布 7 项指标。")
bullet("部署：compose.yaml（四服务 + g01-net + 命名卷 + healthcheck + 网络别名）、frontend/nginx.conf"
       "（静态托管 + /api 反代 + gzip）、.env.example。")
bullet("测试：scripts/ui-smoke-test.mjs 24 项、scripts/ui-receipt-test.mjs 11 项、scripts/serve-dist.mjs。")

h3("10.2.3 余海翔——数据、流程与保障")
bullet("数据库：database/schema.sql（8 表、约 20 个索引、uk_activity_id 等约束）与 seed.sql"
       "（23 条活动覆盖 10 状态、11 条结项、47 条审批记录、127 条状态日志）。")
bullet("后端：ActivityController（15 个接口）、SettlementController（3 个）以及 User / Auth / Club / Dict / File / "
       "Health 六个 Controller；ActivitySupport 承担状态前置校验，OperationLogServiceImpl 写状态日志。")
bullet("后端：账号与票据——UserRegistrar（布隆过滤器 + Redisson 锁 + 唯一索引兜底）、"
       "PasswordResetServiceImpl（Lua 原子计数与验证码校验、token 版本号失效）、"
       "FileServiceImpl 与 MinioObjectStorage（扩展名 + 文件头校验、随机对象键、预览与下载）。")
bullet("前端：待我审核、经费审批、结项审批三个审批页，以及登录、注册、忘记密码三个账号页。")
bullet("部署与运维：k8s/01-configmap.yaml 的 initdb 脚本、F1 故障注入与恢复记录（docs/incident-record.md）、"
       "check-k8s 中的 MinIO / Redis 断言。")
bullet("测试与文档：api-smoke-test.mjs 42 项，注册 / 三角色注册 / 忘记密码 / 密码重置 / 票据 5 个脚本共 86 项，"
       "requirements.md、database-design.md、business-flow-record.md、incident-record.md 四份文档。")

h2("10.3 工作量统计")
table(
    ["成员", "主责文件数", "主责代码行数", "测试", "文档"],
    [
        ["陈俊哲", "28", "3,790", "K8s 清单 32 项", "runbook §4–§5"],
        ["包博文", "58", "6,222", "前端 E2E 35 项", "frontend-design.md"],
        ["余海翔", "48", "6,752", "接口 / 账号 / 票据 128 项 + 单元 18 项", "需求、数据库、流程、事故 4 份"],
        ["合计", "134", "16,764", "213 项", "10 份"],
    ],
    [2.2, 2.6, 2.8, 5.6, 3.6],
)
para("注：行数按主责文件统计（含注释与空行），不含 entity / dto / vo 等公共骨架（约 2,040 行）、构建产物与依赖，"
     "全仓代码与配置约 1.88 万行；测试项数为脚本断言数，同一接口可能被不同脚本重复覆盖。")

h2("10.4 协作机制")
bullet("接口契约先行：先定 docs/requirements.md 的接口与状态表，再各自实现；前端按契约对接，避免“等后端联调”。")
bullet("分支与提交：main 始终保持可构建，功能分支按 backend: / frontend: / deploy: 前缀提交，"
       "单次提交只做一件可独立验证的事。")
bullet("每日联调：固定用 api-smoke-test.mjs 与 ui-smoke-test.mjs 做回归，任一脚本红灯不合并。")
bullet("交叉评审：状态机、权限、事务三处改动必须由另一名成员复核；SQL 变更同步更新 database-design.md。")
bullet("文档与证据同步：每次迭代把命令输出落到 docs/ 与 evidence/，报告中的数据全部来自真实输出。")
bullet("问题闭环：缺陷记录在 7.5 与 docs/incident-record.md，修复后必须复跑对应脚本并留痕。")

h2("10.5 答辩分工")
table(
    ["环节", "主讲", "时长", "内容"],
    [
        ["开场与选题", "陈俊哲", "2 分钟", "痛点、目标与规模基线"],
        ["架构与后端核心", "陈俊哲", "4 分钟", "分层架构、状态机、经费事务与并发控制"],
        ["前端与统计演示", "包博文", "4 分钟", "MVVM、路由守卫、看板指标与现场演示"],
        ["数据与安全保障", "余海翔", "3 分钟", "ER 与索引、账号安全链路、票据存储"],
        ["故障演练与测试", "余海翔", "2 分钟", "F1 故障链、测试矩阵与缺陷修复"],
        ["总结与问答", "全员", "3 分钟", "亮点、不足与改进方向"],
    ],
    [3.6, 2.4, 2.0, 8.0],
)

# ================= 附录 =================
h1("附录 A　接口清单（52 个操作）")

api_rows = []
for _p in sorted(glob.glob(os.path.join(ROOT, "backend/src/main/java/com/g01/club/controller/*.java"))):
    _src = open(_p, encoding="utf-8").read()
    _tag = re.search(r'@Tag\(name = "([^"]+)"\)', _src)
    _tag = _tag.group(1) if _tag else os.path.basename(_p)
    _base = re.search(r'@RequestMapping\("([^"]*)"\)', _src)
    _base = _base.group(1) if _base else ""
    _summary, _roles = None, "登录"
    for _line in _src.splitlines():
        _s = _line.strip()
        _m = re.match(r'@Operation\(summary = "([^"]*)"', _s)
        if _m:
            _summary = _m.group(1)
            continue
        if _s.startswith("@RequireRole"):
            if "anonymous = true" in _s:
                _roles = "公开"
            else:
                _rr = re.findall(r'"(STUDENT|REVIEWER|ADMIN)"', _s)
                _roles = "/".join(_rr) if _rr else "登录"
            continue
        _m = re.match(r"@(Get|Post|Put|Delete|Patch)Mapping\s*(?:\((.*)\))?", _s)
        if _m:
            _sub = ""
            if _m.group(2):
                _pm = re.search(r'"([^"]*)"', _m.group(2))
                _sub = _pm.group(1) if _pm else ""
            api_rows.append([_tag, _m.group(1).upper(), _base + _sub, _roles, _summary or ""])
            _summary, _roles = None, "登录"

api_rows.sort(key=lambda r: r[0])
print("api rows:", len(api_rows))

para("说明：下表由脚本直接解析 Controller 上的 @Tag / @Operation / @RequireRole 注解生成，与代码保持一致；"
     "参数与示例见 http://localhost:8080/doc.html（Knife4j）与 docs/api-doc/openapi.json。")

table(
    ["分组", "方法", "路径", "角色", "摘要"],
    api_rows,
    [2.4, 1.1, 5.6, 2.9, 3.8],
    size=8.5,
)

doc.save(OUT)
print("saved:", OUT)
print("size:", os.path.getsize(OUT))
