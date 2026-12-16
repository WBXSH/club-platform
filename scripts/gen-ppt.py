# -*- coding: utf-8 -*-
"""生成《G01 社团活动与经费申请平台》答辩 PPT（16:9，21 页）。

历史生成脚本：最终项目已另有 Docker 专用答辩 PPT（16 页），本脚本生成的原综合 PPT
保留作历史版本；直接重跑会覆盖旧文件，请先备份。
"""
import os
from lxml import etree
from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_CONNECTOR, MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.oxml.ns import qn
from pptx.util import Inches, Pt

ROOT = r"E:\大三上企业课作业\作业代码\G01-project"
SHOT = os.path.join(ROOT, "docs", "screenshots")
OUT = os.path.join(ROOT, "G01-社团活动与经费申请平台-答辩.pptx")

W, H = 13.333, 7.5
FONT = "微软雅黑"

NAVY = "0F172A"
NAVY2 = "16233B"
INK = "1E293B"
SLATE = "475569"
MUTED = "94A3B8"
BLUE = "2563EB"
BLUE_D = "1D4ED8"
CYAN = "0891B2"
LIGHT = "F1F5F9"
LIGHT2 = "E2E8F0"
WHITE = "FFFFFF"
GREEN = "059669"
AMBER = "B45309"
RED = "DC2626"
PALE_BLUE = "EFF6FF"
PALE_GREEN = "ECFDF5"
PALE_AMBER = "FFFBEB"
PALE_RED = "FEF2F2"

TOTAL = 21

prs = Presentation()
prs.slide_width = Inches(W)
prs.slide_height = Inches(H)
BLANK = prs.slide_layouts[6]


def C(s):
    return RGBColor.from_string(s)


def set_font(run, size=14, bold=False, color=INK, font=FONT, italic=False):
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    run.font.color.rgb = C(color)
    run.font.name = font
    rPr = run._r.get_or_add_rPr()
    ea = rPr.find(qn("a:ea"))
    if ea is None:
        ea = etree.SubElement(rPr, qn("a:ea"))
    ea.set("typeface", font)


def rect(slide, x, y, w, h, fill=None, line=None, lw=0.75, radius=0.06,
         kind=MSO_SHAPE.ROUNDED_RECTANGLE):
    s = slide.shapes.add_shape(kind, Inches(x), Inches(y), Inches(w), Inches(h))
    if fill:
        s.fill.solid()
        s.fill.fore_color.rgb = C(fill)
    else:
        s.fill.background()
    if line:
        s.line.color.rgb = C(line)
        s.line.width = Pt(lw)
    else:
        s.line.fill.background()
    if kind == MSO_SHAPE.ROUNDED_RECTANGLE:
        s.adjustments[0] = radius
    s.shadow.inherit = False
    style = s._element.find(qn("p:style"))
    if style is not None:
        s._element.remove(style)
    return s


def line(slide, x1, y1, x2, y2, color=LIGHT2, w=1.25, dash=None, arrow=False):
    c = slide.shapes.add_connector(MSO_CONNECTOR.STRAIGHT, Inches(x1), Inches(y1),
                                   Inches(x2), Inches(y2))
    c.line.color.rgb = C(color)
    c.line.width = Pt(w)
    ln = c.line._get_or_add_ln()
    if dash:
        d = etree.SubElement(ln, qn("a:prstDash"))
        d.set("val", dash)
    if arrow:
        t = etree.SubElement(ln, qn("a:tailEnd"))
        t.set("type", "triangle")
        t.set("w", "med")
        t.set("len", "med")
    return c


def tb(slide, x, y, w, h, align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP):
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.word_wrap = True
    tf.margin_left = tf.margin_right = tf.margin_top = tf.margin_bottom = 0
    tf.vertical_anchor = anchor
    tf.paragraphs[0].alignment = align
    return tf


def text(slide, x, y, w, h, s, size=14, bold=False, color=INK,
         align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP, line=1.0):
    tf = tb(slide, x, y, w, h, align, anchor)
    p = tf.paragraphs[0]
    p.line_spacing = line
    r = p.add_run()
    r.text = s
    set_font(r, size, bold, color)
    return tf


def paragraph(slide, x, y, w, h, runs, size=12, color=SLATE, line=1.35,
              space=6, align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP):
    """runs: 字符串，或 [(文本, 加粗, 颜色), ...] 列表。"""
    tf = tb(slide, x, y, w, h, align, anchor)
    p = tf.paragraphs[0]
    p.line_spacing = line
    p.space_after = Pt(space)
    p.alignment = align
    if isinstance(runs, str):
        runs = [(runs, False, color)]
    for item in runs:
        t, b, c = (item + (color,))[:3] if len(item) == 2 else item
        r = p.add_run()
        r.text = t
        set_font(r, size, b, c)
    return tf


def bullets(slide, x, y, w, h, items, size=12, color=SLATE, line=1.35, gap=8,
            marker="•", marker_color=BLUE, lead_color=INK, lead_bold=True,
            align=PP_ALIGN.LEFT):
    """items: [(lead, rest), ...]，lead 可为空。"""
    tf = tb(slide, x, y, w, h, align, MSO_ANCHOR.TOP)
    first = True
    for lead, rest in items:
        p = tf.paragraphs[0] if first else tf.add_paragraph()
        first = False
        p.line_spacing = line
        p.space_after = Pt(gap)
        p.alignment = align
        r = p.add_run()
        r.text = marker + "  "
        set_font(r, size, True, marker_color)
        if lead:
            r = p.add_run()
            r.text = lead
            set_font(r, size, lead_bold, lead_color)
        if rest:
            r = p.add_run()
            r.text = rest
            set_font(r, size, False, color)
    return tf


def header(slide, kicker, title, sub=None):
    if kicker:
        rect(slide, 0.62, 0.44, 0.13, 0.13, fill=BLUE, radius=0.02)
        text(slide, 0.84, 0.36, 9.0, 0.28, kicker.upper(), size=9, bold=True,
             color=BLUE)
    text(slide, 0.62, 0.66, 12.1, 0.62, title, size=25, bold=True, color=NAVY)
    if sub:
        text(slide, 0.62, 1.16, 12.0, 0.34, sub, size=11.5, color=SLATE)


def footer(slide, idx):
    line(slide, 0.62, 7.02, 12.71, 7.02, LIGHT2, 0.75)
    text(slide, 0.62, 7.12, 7.0, 0.24, "G01 · 社团活动与经费申请平台", size=8,
         color=MUTED)
    text(slide, 10.7, 7.12, 2.01, 0.24, "%02d / %02d" % (idx, TOTAL), size=8,
         color=MUTED, align=PP_ALIGN.RIGHT)


def progress(slide, part):
    x = 11.55
    for i in range(5):
        color = BLUE if i < part else LIGHT2
        rect(slide, x + i * 0.23, 0.44, 0.16, 0.08, fill=color, radius=0.5)


def bg(slide, color=WHITE):
    fill = slide.background.fill
    fill.solid()
    fill.fore_color.rgb = C(color)


def new_slide(color=WHITE, idx=None, part=None, kicker=None, title=None, sub=None):
    s = prs.slides.add_slide(BLANK)
    bg(s, color)
    if idx is not None:
        footer(s, idx)
    if part is not None:
        progress(s, part)
    if title:
        header(s, kicker, title, sub)
    return s


def chip(slide, x, y, w, label, fill=PALE_BLUE, color=BLUE, h=0.32, size=9.5, bold=True):
    rect(slide, x, y, w, h, fill=fill, radius=0.5)
    text(slide, x, y + 0.045, w, h - 0.08, label, size=size, bold=bold,
         color=color, align=PP_ALIGN.CENTER)


def stat_card(slide, x, y, w, h, value, label, color=BLUE, fill=LIGHT,
              vsize=30, lsize=10):
    rect(slide, x, y, w, h, fill=fill, radius=0.08)
    text(slide, x + 0.22, y + 0.16, w - 0.4, 0.62, value, size=vsize, bold=True,
         color=color, line=0.95)
    text(slide, x + 0.22, y + h - 0.46, w - 0.4, 0.32, label, size=lsize,
         color=SLATE)


def table(slide, headers, rows, x, y, w, h, widths=None, header_fill=NAVY,
          fs=10.5, hfs=10, row_h=None, zebra=True, first_bold=False):
    nrows, ncols = len(rows) + 1, len(headers)
    shp = slide.shapes.add_table(nrows, ncols, Inches(x), Inches(y), Inches(w), Inches(h))
    tbl = shp.table
    tbl.first_row = True
    tbl.horz_banding = False
    if widths:
        for i, cw in enumerate(widths):
            tbl.columns[i].width = Inches(cw)
    if row_h:
        for i in range(nrows):
            tbl.rows[i].height = Inches(row_h[0] if i == 0 else row_h[1])

    def set_cell(cell, s, bold, color, bg):
        cell.fill.solid()
        cell.fill.fore_color.rgb = C(bg)
        cell.margin_left = Inches(0.09)
        cell.margin_right = Inches(0.06)
        cell.margin_top = Inches(0.04)
        cell.margin_bottom = Inches(0.04)
        cell.vertical_anchor = MSO_ANCHOR.MIDDLE
        tf = cell.text_frame
        tf.word_wrap = True
        for k, line_text in enumerate(str(s).split("\n")):
            p = tf.paragraphs[0] if k == 0 else tf.add_paragraph()
            p.alignment = PP_ALIGN.LEFT
            r = p.add_run()
            r.text = line_text
            set_font(r, fs if color != WHITE else hfs, bold, color)

    for j, hd in enumerate(headers):
        set_cell(tbl.cell(0, j), hd, True, WHITE, header_fill)
    for i, row in enumerate(rows):
        bgc = WHITE if (i % 2 == 0 or not zebra) else LIGHT
        for j, v in enumerate(row):
            set_cell(tbl.cell(i + 1, j), str(v), first_bold and j == 0, INK, bgc)
    return tbl


def screenshot(slide, name, x, y, w, h, caption=None, chrome=True):
    path = os.path.join(SHOT, name)
    iw, ih = Image.open(path).size
    rect(slide, x, y, w, h, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.035)
    top = 0.0
    if chrome:
        rect(slide, x, y, w, 0.26, fill=LIGHT, radius=0.16)
        rect(slide, x, y + 0.16, w, 0.10, fill=LIGHT, radius=0.0)
        for i, col in enumerate([RED, "F59E0B", GREEN]):
            c = rect(slide, x + 0.14 + i * 0.17, y + 0.09, 0.08, 0.08, fill=col,
                     radius=0.5)
        text(slide, x + 0.72, y + 0.045, w - 0.9, 0.18, "localhost:8081", size=7.5,
             color=MUTED)
        top = 0.30
    pad = 0.10
    aw, ah = w - 2 * pad, h - top - pad
    scale = min(aw / iw, ah / ih)
    dw, dh = iw * scale, ih * scale
    dx = x + (w - dw) / 2
    dy = y + top + (h - top - dh) / 2
    slide.shapes.add_picture(path, Inches(dx), Inches(dy), Inches(dw), Inches(dh))
    if caption:
        text(slide, x, y + h + 0.08, w, 0.26, caption, size=8.5, color=MUTED)


def numbered_row(slide, x, y, w, num, title, desc, color=BLUE, num_size=13):
    rect(slide, x, y, 0.42, 0.42, fill=PALE_BLUE if color == BLUE else LIGHT, radius=0.5)
    text(slide, x, y + 0.09, 0.42, 0.26, num, size=num_size, bold=True, color=color,
         align=PP_ALIGN.CENTER)
    text(slide, x + 0.6, y - 0.02, w - 0.6, 0.3, title, size=13.5, bold=True, color=INK)
    text(slide, x + 0.6, y + 0.3, w - 0.6, 0.5, desc, size=10.5, color=SLATE, line=1.3)


# ============================================================
# 01 封面
# ============================================================
s = prs.slides.add_slide(BLANK)
bg(s, NAVY)

# 右侧预览面板
rect(s, 7.35, 0.72, 5.35, 6.05, fill=NAVY2, line="26354F", lw=1.0, radius=0.05)
text(s, 7.62, 0.98, 4.6, 0.24, "SYSTEM PREVIEW", size=8, bold=True, color="38BDF8")
text(s, 7.62, 1.22, 4.7, 0.3, "管理员工作台 · 真实运行截图", size=10, color="CBD5E1")
screenshot(s, "09-dashboard-admin.png", 7.62, 1.62, 4.82, 2.78, chrome=True)
text(s, 7.62, 4.58, 4.82, 0.26, "经费使用率与预算占用率一屏可见", size=9, color="7DD3FC")
text(s, 7.62, 4.98, 4.82, 0.9,
     "Vue 3 SPA · Spring Boot 3.3 · MySQL 8 · Redis 7 · MinIO",
     size=9.5, color="94A3B8", line=1.6)
text(s, 7.62, 5.95, 4.82, 0.3, "G01 / 2026", size=9, color="475569")

# 左侧主信息
text(s, 0.9, 0.95, 5.9, 0.3, "企业课 · 课程设计答辩", size=12, bold=True, color="38BDF8")
text(s, 0.9, 1.45, 6.2, 1.9, "社团活动与\n经费申请平台", size=42, bold=True,
     color=WHITE, line=1.12)
text(s, 0.9, 3.55, 6.1, 0.9,
     "活动申请 → 指导老师审核 → 经费审批 → 活动执行 → 结项报销，\n全流程线上化，每一笔经费都可追溯。",
     size=13, color="CBD5E1", line=1.65)
rect(s, 0.9, 4.62, 1.1, 0.05, fill=BLUE, radius=0.0)

chips = ["Vue 3", "Spring Boot 3.3", "MySQL 8", "Redis", "MinIO", "Kubernetes"]
cx = 0.9
for label in chips:
    cw = 0.26 + len(label) * 0.075
    rect(s, cx, 4.95, cw, 0.34, fill="1B2A44", line="2B3D5C", lw=0.75, radius=0.5)
    text(s, cx, 5.02, cw, 0.22, label, size=8, color="CBD5E1", align=PP_ALIGN.CENTER)
    cx += cw + 0.11

text(s, 0.9, 5.62, 6.2, 0.3, "52 个接口　·　8 张表　·　10 个状态　·　213 项测试断言",
     size=9.5, color="64748B")
text(s, 0.9, 6.12, 6.0, 0.32, "答辩人：陈俊哲　包博文　余海翔", size=12.5, bold=True,
     color=WHITE)
text(s, 0.9, 6.52, 6.0, 0.3, "组号 G01　|　2026 年 12 月", size=10, color="94A3B8")

# ============================================================
# 02 目录
# ============================================================
s = new_slide(idx=2, part=0, kicker="CONTENTS", title="今天讲五件事",
              sub="从痛点出发，讲清楚设计取舍、核心实现、交付验证与三人分工")

items = [
    ("01", "选题与需求", "三个痛点、三类角色、10 个状态的状态机"),
    ("02", "架构与设计", "前后端分离架构、8 张表的数据模型"),
    ("03", "核心实现", "经费原子性、并发幂等、账号安全、票据存储"),
    ("04", "交付与验证", "Compose / K8s、故障演练、213 项测试断言"),
    ("05", "分工与总结", "三人分工、项目亮点、边界与下一步"),
]
y = 1.68
for i, (num, name, desc) in enumerate(items):
    text(s, 0.62, y + 0.02, 0.8, 0.5, num, size=22, bold=True,
         color=BLUE if i < 3 else SLATE)
    text(s, 1.42, y, 5.6, 0.36, name, size=16, bold=True, color=NAVY)
    text(s, 1.42, y + 0.38, 6.0, 0.3, desc, size=10.5, color=SLATE)
    if i < 4:
        line(s, 0.62, y + 0.86, 7.3, y + 0.86, LIGHT2, 0.75)
    y += 0.99

rect(s, 8.3, 1.62, 4.4, 4.85, fill=LIGHT, radius=0.05)
text(s, 8.62, 1.86, 3.8, 0.28, "项目速览", size=9, bold=True, color=BLUE)
quick = [("52", "RESTful 接口"), ("8", "数据表"), ("10", "活动状态"), ("17", "路由页面")]
for i, (v, lab) in enumerate(quick):
    qx = 8.62 + (i % 2) * 1.95
    qy = 2.24 + (i // 2) * 1.34
    text(s, qx, qy, 1.8, 0.62, v, size=28, bold=True, color=NAVY)
    text(s, qx, qy + 0.62, 1.8, 0.3, lab, size=9.5, color=SLATE)
line(s, 8.62, 4.88, 12.35, 4.88, "DCE3EE", 0.75)
text(s, 8.62, 5.05, 3.7, 0.8, "三人小组 · 16,764 行主责代码\n213 项自动化测试断言", size=10,
     color=SLATE, line=1.6)

# ============================================================
# 03 痛点与目标
# ============================================================
s = new_slide(idx=3, part=1, kicker="PART 01 · 选题与需求",
              title="纸质表格撑不住每年的活动与经费",
              sub="三个真实痛点，对应平台的三条设计主线")

pain = [
    ("01", "流程不透明", "单据卡在谁手里只能靠问，驳回原因没有留痕，事后无法复盘。"),
    ("02", "额度失控", "社团是否超预算要等报销时才发现，先查后扣在并发下必然超卖。"),
    ("03", "统计靠人工", "经费使用率月底手工汇总，口径不一致，无法回答“钱花在哪”。"),
]
y = 1.78
for num, name, desc in pain:
    rect(s, 0.62, y, 6.3, 1.32, fill=LIGHT, radius=0.08)
    text(s, 0.86, y + 0.2, 0.6, 0.4, num, size=17, bold=True, color=BLUE)
    text(s, 1.44, y + 0.17, 4.9, 0.32, name, size=14, bold=True, color=NAVY)
    text(s, 1.44, y + 0.55, 5.1, 0.62, desc, size=10.5, color=SLATE, line=1.35)
    y += 1.5

rect(s, 7.2, 1.72, 5.5, 4.5, fill=NAVY, radius=0.06)
text(s, 7.52, 1.96, 4.8, 0.28, "平台解法", size=9, bold=True, color="38BDF8")
sol = [
    ("状态机 + 状态日志", "13 条流转全部留痕，非法组合统一 40900"),
    ("SQL 层原子扣减", "判断与扣减同一条语句，影响 0 行即回滚"),
    ("待办集中", "按角色聚合待审、待批、待结项"),
    ("实时聚合", "7 项指标一条 SQL，经费使用率随时可查"),
]
sy = 2.42
for lead, rest in sol:
    text(s, 7.52, sy, 0.26, 0.26, "✓", size=12, bold=True, color="34D399")
    text(s, 7.86, sy - 0.01, 4.5, 0.28, lead, size=11.5, bold=True, color=WHITE)
    text(s, 7.86, sy + 0.3, 4.45, 0.28, rest, size=9.5, color="94A3B8")
    sy += 0.82

text(s, 0.62, 6.32, 5.0, 0.28, "规模基线", size=9, bold=True, color=MUTED)
chips = ["3 类角色", "8 张表", "52 个接口", "10 个状态", "17 个页面"]
cx = 0.62
for label in chips:
    cw = 0.34 + len(label) * 0.105
    chip(s, cx, 6.58, cw, label, fill=PALE_BLUE, color=BLUE_D, h=0.3, size=8.8)
    cx += cw + 0.12

# ============================================================
# 04 角色与权限
# ============================================================
s = new_slide(idx=4, part=1, kicker="PART 01 · 角色与权限",
              title="三类角色，两层校验",
              sub="菜单按角色渲染，接口按注解拦截，数据按归属过滤")

roles = [
    ("STUDENT", "学生", "发起申请、提交结项、查看本人单据", "仅本人创建的单据", BLUE, PALE_BLUE),
    ("REVIEWER", "审核员", "社团指导老师，审核活动必要性与合规性", "所指导社团的全部单据", CYAN, "ECFEFF"),
    ("ADMIN", "管理员", "团委 / 财务，经费审批、结项审批、主数据维护", "全平台", "7C3AED", "F5F3FF"),
]
for i, (code, name, desc, scope, color, fill) in enumerate(roles):
    x = 0.62 + i * 4.12
    rect(s, x, 1.72, 3.9, 1.95, fill=fill, radius=0.07)
    text(s, x + 0.26, 1.9, 3.3, 0.24, code, size=8.5, bold=True, color=color)
    text(s, x + 0.26, 2.16, 3.3, 0.34, name, size=16, bold=True, color=NAVY)
    text(s, x + 0.26, 2.6, 3.4, 0.5, desc, size=9.5, color=SLATE, line=1.3)
    text(s, x + 0.26, 3.22, 3.4, 0.28, "数据范围：" + scope, size=9, bold=True, color=color)

text(s, 0.62, 3.98, 5.6, 0.3, "两层校验，缺一不可", size=10, bold=True, color=NAVY)
paragraph(s, 0.62, 4.34, 6.0, 0.6,
          [("接口级：", True, INK), ("@RequireRole 在 JwtInterceptor 中校验，未登录 40100、越权 40300。", False, SLATE)],
          size=10.5, line=1.45)
paragraph(s, 0.62, 4.94, 6.0, 0.6,
          [("数据级：", True, INK), ("Service 判定学生仅本人、审核员本社团、管理员全平台。", False, SLATE)],
          size=10.5, line=1.45)
paragraph(s, 0.62, 5.54, 6.0, 0.5,
          [("硬规则：", True, RED), ("任何人不得审批自己提交的单据（applicantId ≠ currentUserId）。", False, SLATE)],
          size=10.5, line=1.45)

rect(s, 7.05, 3.95, 5.65, 2.25, fill=WHITE, line=LIGHT2, lw=1.0, radius=0.05)
text(s, 7.3, 4.12, 5.1, 0.26, "越权实测（全部返回 40300）", size=9, bold=True, color=RED)
tests = [
    "学生查看他人单据详情",
    "学生直接调用审核 / 经费接口",
    "审核员跨社团访问单据",
    "审批自己提交的单据",
]
ty = 4.48
for t in tests:
    text(s, 7.3, ty, 0.2, 0.22, "×", size=10, bold=True, color=RED)
    text(s, 7.6, ty - 0.02, 4.9, 0.24, t, size=9.5, color=SLATE)
    ty += 0.4

text(s, 0.62, 6.35, 12.1, 0.4,
     "前端守卫与按钮级 v-if 只用于体验优化：改 URL 或用 Postman 直调，后端仍会拦下。",
     size=10.5, bold=True, color=BLUE_D)

# ============================================================
# 05 状态机
# ============================================================
s = new_slide(idx=5, part=1, kicker="PART 01 · 业务流程",
              title="10 个状态、13 条流转，收敛到一个 transition()",
              sub="合法路径只有一条主链 + 驳回重提 + 取消；未列出的组合一律 40900")

NW, NH = 1.72, 0.64
row1_y, mid_y, row2_y = 1.75, 3.42, 5.0
xs = [0.62, 2.92, 5.22, 7.52]
main = [
    ("草稿", "DRAFT", BLUE, PALE_BLUE),
    ("待审核", "PENDING_REVIEW", BLUE, PALE_BLUE),
    ("待经费审批", "PENDING_FUND", BLUE, PALE_BLUE),
    ("已批准", "APPROVED", BLUE, PALE_BLUE),
]
for (cn, code, color, fill), x in zip(main, xs):
    rect(s, x, row1_y, NW, NH, fill=fill, line=color, lw=1.0, radius=0.12)
    text(s, x, row1_y + 0.11, NW, 0.26, cn, size=11, bold=True, color=NAVY,
         align=PP_ALIGN.CENTER)
    text(s, x, row1_y + 0.39, NW, 0.2, code, size=7, color=color,
         align=PP_ALIGN.CENTER)

# 中排：取消 / 审核驳回 / 经费驳回
side = [
    ("已取消", "CANCELLED", 0.62, "64748B", LIGHT),
    ("审核驳回", "REVIEW_REJECTED", 2.92, AMBER, PALE_AMBER),
    ("经费超额驳回", "FUND_REJECTED", 5.22, AMBER, PALE_AMBER),
]
for cn, code, x, color, fill in side:
    rect(s, x, mid_y, NW, NH, fill=fill, line=color, lw=1.0, radius=0.12)
    text(s, x, mid_y + 0.11, NW, 0.26, cn, size=10.5, bold=True, color=NAVY,
         align=PP_ALIGN.CENTER)
    text(s, x, mid_y + 0.39, NW, 0.2, code, size=6.5, color=color,
         align=PP_ALIGN.CENTER)

# 下排（从右向左）
row2 = [
    ("执行中", "IN_PROGRESS", 7.52, CYAN, "ECFEFF"),
    ("待结项", "PENDING_SETTLEMENT", 5.22, BLUE, PALE_BLUE),
    ("已结项", "SETTLED", 2.92, GREEN, PALE_GREEN),
]
for cn, code, x, color, fill in row2:
    rect(s, x, row2_y, NW, NH, fill=fill, line=color, lw=1.0, radius=0.12)
    text(s, x, row2_y + 0.11, NW, 0.26, cn, size=11, bold=True, color=NAVY,
         align=PP_ALIGN.CENTER)
    text(s, x, row2_y + 0.39, NW, 0.2, code, size=7, color=color,
         align=PP_ALIGN.CENTER)

# 主链箭头
for i in range(3):
    x1 = xs[i] + NW
    x2 = xs[i + 1]
    line(s, x1, row1_y + NH / 2, x2, row1_y + NH / 2, BLUE, 1.75, arrow=True)
    text(s, x1 + 0.02, row1_y + NH / 2 - 0.34, x2 - x1 - 0.04, 0.24, str(i + 1),
         size=8, bold=True, color=BLUE, align=PP_ALIGN.CENTER)

line(s, xs[3] + NW / 2, row1_y + NH, xs[3] + NW / 2, row2_y, BLUE, 1.75, arrow=True)
text(s, xs[3] + NW / 2 + 0.06, 3.78, 0.4, 0.24, "4", size=8, bold=True, color=BLUE)

line(s, 7.52, row2_y + NH / 2, 5.22 + NW, row2_y + NH / 2, BLUE, 1.75, arrow=True)
text(s, 7.08, row2_y + NH / 2 - 0.32, 0.3, 0.24, "5", size=8, bold=True, color=BLUE)
line(s, 5.22, row2_y + NH / 2, 2.92 + NW, row2_y + NH / 2, BLUE, 1.75, arrow=True)
text(s, 4.78, row2_y + NH / 2 - 0.32, 0.3, 0.24, "6", size=8, bold=True, color=BLUE)

# 驳回 / 取消（虚线）
line(s, 0.62 + NW / 2, row1_y + NH, 0.62 + NW / 2, mid_y, "94A3B8", 1.25, dash="dash",
     arrow=True)
line(s, 2.92 + NW / 2, row1_y + NH, 2.92 + NW / 2, mid_y, AMBER, 1.25, dash="dash",
     arrow=True)
line(s, 5.22 + NW / 2, row1_y + NH, 5.22 + NW / 2, mid_y, AMBER, 1.25, dash="dash",
     arrow=True)
# 重提（双向虚线弧用一个反向箭头表示）
line(s, 2.92 + NW / 2 + 0.12, mid_y, 2.92 + NW / 2 + 0.12, row1_y + NH, AMBER, 1.0,
     dash="dash", arrow=True)
line(s, 5.22 + NW / 2 + 0.12, mid_y, 5.22 + NW / 2 + 0.12, row1_y + NH, AMBER, 1.0,
     dash="dash", arrow=True)

# 图例
text(s, 9.6, 1.78, 3.1, 0.26, "图例", size=9, bold=True, color=NAVY)
line(s, 9.6, 2.2, 10.2, 2.2, BLUE, 1.75, arrow=True)
text(s, 10.3, 2.07, 2.4, 0.24, "主流程 7 步", size=9, color=SLATE)
line(s, 9.6, 2.6, 10.2, 2.6, AMBER, 1.25, dash="dash", arrow=True)
text(s, 10.3, 2.47, 2.4, 0.24, "驳回 / 重提", size=9, color=SLATE)
line(s, 9.6, 3.0, 10.2, 3.0, "94A3B8", 1.25, dash="dash", arrow=True)
text(s, 10.3, 2.87, 2.4, 0.24, "取消", size=9, color=SLATE)

text(s, 9.6, 3.35, 3.2, 2.5,
     "1 提交\n2 审核通过\n3 经费批准\n4 开始活动\n5 结束并结项\n6 结项通过",
     size=8.5, color=SLATE, line=1.5)

text(s, 0.62, 6.1, 12.1, 0.5,
     "异常分支同样在页面上可完整演示：经费超额驳回、审核驳回后重提、结项驳回退回执行中、取消释放预算、双击提交返回 40901。",
     size=9.5, color=MUTED)

# ============================================================
# 06 技术架构
# ============================================================
s = new_slide(idx=6, part=2, kicker="PART 02 · 系统设计",
              title="前后端分离：浏览器 → 网关 → 应用 → 存储",
              sub="接口一律相对路径 /api，同一份前端镜像在 Compose 与 K8s 中通用")

def layer(slide, y, h, title, desc, color, fill):
    rect(slide, 0.62, y, 7.6, h, fill=fill, line=color, lw=1.0, radius=0.05)
    text(slide, 0.9, y + 0.13, 7.0, 0.3, title, size=12.5, bold=True, color=NAVY)
    text(slide, 0.9, y + 0.46, 7.0, h - 0.5, desc, size=9.5, color=SLATE, line=1.35)

layer(s, 1.72, 0.95, "浏览器 · Vue 3 SPA", "Element Plus 组件 · Pinia 登录态 · Vue Router 守卫 · Axios 统一封装", BLUE, PALE_BLUE)
layer(s, 2.92, 0.95, "Nginx", "静态资源托管 · /api 反向代理到 g01-backend:8080 · gzip", CYAN, "ECFEFF")
layer(s, 4.12, 1.05, "Spring Boot 3.3 应用", "Controller → Service → Mapper 分层 · JWT 拦截器 · @RequireRole · 全局异常 → 统一错误码", "7C3AED", "F5F3FF")

stores = [
    ("MySQL 8", "8 张表\n事务与唯一约束"),
    ("Redis 7", "布隆过滤器\n验证码 / 分布式锁"),
    ("MinIO", "票据文件\n元数据 JSON"),
    ("短信通道", "log / http\naliyun-pnvs"),
]
for i, (name, desc) in enumerate(stores):
    x = 0.62 + i * 1.93
    rect(s, x, 5.45, 1.78, 0.98, fill=LIGHT, radius=0.06)
    text(s, x + 0.15, 5.56, 1.55, 0.26, name, size=10, bold=True, color=NAVY)
    text(s, x + 0.15, 5.86, 1.5, 0.5, desc, size=8, color=SLATE, line=1.3)

for yy in (2.67, 3.87, 5.17):
    line(s, 4.42, yy, 4.42, yy + (0.25 if yy < 5 else 0.28), BLUE, 1.5, arrow=True)

# 右侧要点
rect(s, 8.55, 1.72, 4.15, 4.7, fill=NAVY, radius=0.05)
text(s, 8.85, 1.95, 3.6, 0.26, "关键约束", size=9, bold=True, color="38BDF8")
points = [
    ("接口全部相对路径 /api", "部署到任何域名都不用改前端代码"),
    ("后端无状态", "JWT + ThreadLocal，天然支持多副本水平扩容"),
    ("配置与镜像分离", "密码与地址全部走环境变量 / Secret"),
    ("四层可独立替换", "Nginx 换 CDN、MinIO 换云 OSS 都不影响业务代码"),
]
py = 2.4
for lead, rest in points:
    text(s, 8.85, py, 0.2, 0.24, "—", size=9, bold=True, color="38BDF8")
    text(s, 9.1, py - 0.02, 3.4, 0.28, lead, size=10.5, bold=True, color=WHITE)
    text(s, 9.1, py + 0.28, 3.4, 0.45, rest, size=8.5, color="94A3B8", line=1.3)
    py += 0.95

# ============================================================
# 07 数据库 ER
# ============================================================
s = new_slide(idx=7, part=2, kicker="PART 02 · 数据设计",
              title="8 张表：主数据、业务单据、留痕三层",
              sub="单据表扛业务，留痕表扛追溯，主数据表提供预算与字典口径")

def grp(x, w, title, sub):
    rect(s, x, 1.68, w, 3.95, fill=LIGHT, radius=0.05)
    text(s, x + 0.24, 1.84, w - 0.4, 0.26, title, size=9.5, bold=True, color=BLUE)
    text(s, x + 0.24, 2.1, w - 0.4, 0.22, sub, size=7.5, color=MUTED)

grp(0.62, 3.55, "主数据", "预算与字典的唯一定义")
grp(4.5, 4.35, "业务单据", "一张主单 + 明细 + 结项单")
grp(9.15, 3.55, "留痕", "每次流转都可回放")

def tbox(x, y, w, h, name, fields, color=BLUE, fill=WHITE):
    rect(s, x, y, w, h, fill=fill, line=LIGHT2, lw=0.9, radius=0.05)
    rect(s, x, y, 0.05, h, fill=color, radius=0.0)
    text(s, x + 0.18, y + 0.1, w - 0.3, 0.26, name, size=9.5, bold=True, color=NAVY)
    text(s, x + 0.18, y + 0.37, w - 0.3, h - 0.4, fields, size=7.5, color=SLATE, line=1.3)

tbox(0.86, 2.4, 3.05, 0.72, "sys_user", "账号 / BCrypt / 角色 / club_id / tokenVersion", BLUE)
tbox(0.86, 3.28, 3.05, 0.72, "club", "budget_total / budget_used / advisor_user_id", CYAN)
tbox(0.86, 4.16, 3.05, 0.72, "sys_dict", "活动类别 / 驳回原因 / 经费科目", "64748B")

tbox(4.78, 2.32, 3.85, 0.9, "activity", "状态 × 10 / version 乐观锁 / 单号 UK", BLUE, PALE_BLUE)
tbox(4.78, 3.45, 1.82, 0.8, "activity_item", "经费明细", BLUE)
tbox(6.81, 3.45, 1.82, 0.8, "settlement", "结项单 / 票据", GREEN)

tbox(9.38, 2.35, 3.08, 0.85, "approval_record", "审批步骤 / 动作 / 意见 / 操作人", AMBER)
tbox(9.38, 3.5, 3.08, 0.85, "status_log", "biz_type + biz_id / 前后状态 / 操作人", AMBER)

# 关系
line(s, 3.91, 2.76, 4.78, 2.72, BLUE, 1.1, arrow=True)
line(s, 3.91, 3.64, 4.78, 3.02, CYAN, 1.1, arrow=True)
text(s, 3.96, 2.48, 0.7, 0.2, "1:N", size=7, color=BLUE)
text(s, 3.96, 3.36, 0.7, 0.2, "1:N", size=7, color=CYAN)
line(s, 5.3, 3.22, 5.3, 3.45, BLUE, 1.1, arrow=True)
line(s, 7.72, 3.22, 7.72, 3.45, GREEN, 1.1, arrow=True)
text(s, 5.36, 3.24, 0.6, 0.2, "1:N", size=7, color=BLUE)
text(s, 7.78, 3.24, 0.6, 0.2, "1:1", size=7, color=GREEN)
line(s, 8.63, 2.6, 9.38, 2.78, AMBER, 1.1, arrow=True)
line(s, 8.63, 3.85, 9.38, 3.95, AMBER, 1.1, arrow=True)
text(s, 8.66, 2.4, 0.7, 0.2, "1:N", size=7, color=AMBER)
text(s, 8.66, 3.6, 0.7, 0.2, "1:N", size=7, color=AMBER)

# 关键约束
facts = [("uk_activity_no", "单号唯一"), ("uk_activity_id", "一活动一结项"),
         ("idx_status_created", "待办与趋势"), ("version", "乐观锁")]
fx = 0.62
for name, note in facts:
    rect(s, fx, 5.86, 2.2, 0.62, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.05)
    text(s, fx + 0.14, 5.95, 2.0, 0.22, name, size=7.5, bold=True, color=BLUE_D)
    text(s, fx + 0.14, 6.16, 2.0, 0.22, note, size=7.5, color=MUTED)
    fx += 2.34

text(s, 10.1, 5.9, 3.0, 0.6, "23 条活动覆盖 10 状态\n经费使用率 27.75%",
     size=8.5, color=SLATE, line=1.45)
text(s, 4.78, 4.45, 3.8, 0.7,
     "结项单由 uk_activity_id 保证一活动一条；\n明细合计必须等于申请金额。",
     size=8, color=MUTED, line=1.4)
text(s, 9.38, 4.55, 3.1, 0.7,
     "每次审批与流转各写一条记录，\n详情页按时间线回放。",
     size=8, color=MUTED, line=1.4)

# ============================================================
# 08 经费审批原子性
# ============================================================
s = new_slide(idx=8, part=3, kicker="PART 03 · 核心实现",
              title="难点① 四张表要么都成功，要么都回滚",
              sub="经费审批在同一事务内写活动、预算、审批记录与状态日志")

steps = [
    ("1", "状态 CAS", "activity: PENDING_FUND → APPROVED，version + 1"),
    ("2", "预算原子扣减", "club.budget_used += 批准金额，WHERE 判断剩余额度"),
    ("3", "写审批记录", "approval_record 记录 FUND 步骤与动作"),
    ("4", "写状态日志", "status_log 留痕，详情页时间线可回放"),
]
y = 1.85
for num, name, desc in steps:
    rect(s, 0.82, y, 0.4, 0.4, fill=PALE_BLUE, radius=0.5)
    text(s, 0.82, y + 0.08, 0.4, 0.24, num, size=11, bold=True, color=BLUE,
         align=PP_ALIGN.CENTER)
    if num != "4":
        line(s, 1.02, y + 0.4, 1.02, y + 0.78, LIGHT2, 1.5)
    text(s, 1.38, y - 0.02, 4.4, 0.3, name, size=12.5, bold=True, color=NAVY)
    text(s, 1.38, y + 0.28, 5.0, 0.3, desc, size=9, color=SLATE)
    y += 0.8

rect(s, 0.82, 5.2, 5.55, 0.86, fill=PALE_RED, radius=0.06)
text(s, 1.02, 5.33, 5.2, 0.6,
     "任一步影响行数为 0 → 抛业务异常 → @Transactional 整体回滚，活动回到 PENDING_FUND。",
     size=9, bold=True, color=RED, line=1.4)

# SQL 卡片
rect(s, 6.75, 1.82, 5.95, 2.28, fill=NAVY, radius=0.05)
text(s, 7.0, 1.98, 5.4, 0.24, "预算原子条件更新", size=8.5, bold=True, color="38BDF8")
box = s.shapes.add_textbox(Inches(7.0), Inches(2.3), Inches(5.45), Inches(1.7))
tf = box.text_frame
tf.word_wrap = True
tf.margin_left = tf.margin_right = tf.margin_top = tf.margin_bottom = 0
for i, ln_text in enumerate([
        "UPDATE club",
        "   SET budget_used = budget_used + #{amt}",
        " WHERE id = #{clubId}",
        "   AND budget_total - budget_used >= #{amt};"]):
    p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
    p.line_spacing = 1.5
    r = p.add_run()
    r.text = ln_text
    set_font(r, 9.5, False, "E2E8F0", "Consolas")

# 对比
rect(s, 6.75, 4.3, 2.85, 1.35, fill=PALE_RED, radius=0.06)
text(s, 6.95, 4.44, 2.5, 0.24, "先查后扣  ✕", size=9.5, bold=True, color=RED)
text(s, 6.95, 4.74, 2.5, 0.8, "查询与扣减之间留出时间窗，并发下必然超卖（TOCTOU）。",
     size=8, color=SLATE, line=1.35)
rect(s, 9.75, 4.3, 2.95, 1.35, fill=PALE_GREEN, radius=0.06)
text(s, 9.95, 4.44, 2.6, 0.24, "条件更新  ✓", size=9.5, bold=True, color=GREEN)
text(s, 9.95, 4.74, 2.6, 0.8, "判断与扣减在同一条语句里，由行锁保证原子性。",
     size=8, color=SLATE, line=1.35)

# 实测
text(s, 0.82, 6.28, 2.0, 0.24, "实测结果", size=8, bold=True, color=MUTED)
res = ["批准额超上限 → 42200", "预算不足 → 整体回滚", "取消活动 → 释放已占预算"]
rx = 0.82
for r_ in res:
    cw = 0.3 + len(r_) * 0.078
    chip(s, rx, 6.52, cw, r_, fill=PALE_GREEN, color=GREEN, h=0.3, size=8)
    rx += cw + 0.12

# ============================================================
# 09 并发与幂等
# ============================================================
s = new_slide(idx=9, part=3, kicker="PART 03 · 核心实现",
              title="难点② 把并发冲突变成可判定的错误码",
              sub="数据库条件更新 → 唯一约束 → 应用层版本号，三道防线")

rows = [
    ("同一社团并发申请", "条件更新影响 0 行", "42200 经费超额"),
    ("同一单据两次审批", "version 乐观锁失败", "40901 并发冲突"),
    ("一活动两条结项单", "uk_activity_id 唯一索引", "40901 并发冲突"),
    ("双击提交按钮", "按钮 loading + 服务端 CAS", "40901 请勿重复提交"),
]
y = 1.82
for name, how, code in rows:
    rect(s, 0.62, y, 6.3, 0.98, fill=LIGHT, radius=0.06)
    text(s, 0.84, y + 0.12, 2.6, 0.28, name, size=10, bold=True, color=NAVY)
    text(s, 0.84, y + 0.48, 3.4, 0.26, how, size=8.5, color=SLATE)
    chip(s, 4.85, y + 0.32, 1.95, code, fill=PALE_RED, color=RED, h=0.32, size=7.8)
    y += 1.12

# SQL 卡片
rect(s, 7.25, 1.82, 5.45, 2.1, fill=NAVY, radius=0.05)
text(s, 7.5, 1.97, 4.9, 0.24, "状态条件更新（乐观锁）", size=8.5, bold=True, color="38BDF8")
box = s.shapes.add_textbox(Inches(7.5), Inches(2.3), Inches(4.95), Inches(1.5))
tf = box.text_frame
tf.word_wrap = True
tf.margin_left = tf.margin_right = tf.margin_top = tf.margin_bottom = 0
for i, ln_text in enumerate([
        "UPDATE activity",
        "   SET status = #{to}, version = version + 1",
        " WHERE id = #{id} AND status = #{from}",
        "   AND version = #{version} AND deleted = 0;"]):
    p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
    p.line_spacing = 1.5
    r = p.add_run()
    r.text = ln_text
    set_font(r, 9, False, "E2E8F0", "Consolas")

text(s, 7.25, 4.15, 5.4, 0.28, "错误码约定", size=9, bold=True, color=NAVY)
codes = [("40900", "非法状态流转"), ("40901", "并发冲突 / 重复提交"), ("42200", "经费超额")]
cy = 4.48
for code, desc in codes:
    text(s, 7.25, cy, 0.85, 0.26, code, size=10, bold=True, color=RED)
    text(s, 8.15, cy, 3.2, 0.26, desc, size=9.5, color=SLATE)
    cy += 0.42

text(s, 7.25, 5.95, 5.4, 0.6,
     "所有流转只有一个入口：影响行数为 0 即视为并发失败，业务层不需要额外的 synchronized。",
     size=8.8, color=MUTED, line=1.45)

# ============================================================
# 10 账号安全
# ============================================================
s = new_slide(idx=10, part=3, kicker="PART 03 · 账号安全",
              title="难点③ 注册与找回密码，Redis 承担原子性",
              sub="布隆过滤器初筛、分布式锁防重、Lua 把「计数 + 过期 + 校验」变成原子操作")

text(s, 0.62, 1.7, 2.4, 0.24, "注册链路", size=9, bold=True, color=BLUE)
reg = ["提交表单", "Bloom 初筛", "Redisson 锁", "唯一索引兜底", "回填过滤器"]
x = 0.62
for i, label in enumerate(reg):
    w = 1.9 if i != 3 else 2.15
    rect(s, x, 1.98, w, 0.62, fill=PALE_BLUE, line=BLUE, lw=0.9, radius=0.1)
    text(s, x, 2.14, w, 0.28, label, size=8.8, bold=True, color=BLUE_D,
         align=PP_ALIGN.CENTER)
    if i < 4:
        line(s, x + w, 2.29, x + w + 0.22, 2.29, BLUE, 1.25, arrow=True)
    x += w + 0.22

text(s, 0.62, 3.0, 2.4, 0.24, "找回密码链路", size=9, bold=True, color=CYAN)
pwd = ["输入用户名", "Lua 限流", "短信通道", "Lua 校验", "重置密码", "token +1"]
x = 0.62
for i, label in enumerate(pwd):
    w = 1.55 if i != 3 else 1.5
    rect(s, x, 3.28, w, 0.62, fill="ECFEFF", line=CYAN, lw=0.9, radius=0.1)
    text(s, x, 3.44, w, 0.28, label, size=8.5, bold=True, color="0E7490",
         align=PP_ALIGN.CENTER)
    if i < 5:
        line(s, x + w, 3.59, x + w + 0.2, 3.59, CYAN, 1.25, arrow=True)
    x += w + 0.2

# 三个说明卡
cards = [
    ("验证码策略", "6 位数字，5 分钟有效，最多 5 次尝试；同 IP 每分钟 5 次。", CYAN, "ECFEFF"),
    ("一次性消费", "校验成功即删除；重置流程结束后才提升 token 版本号。", BLUE, PALE_BLUE),
    ("旧 token 失效", "JWT 携带 tokenVersion，重置密码后版本 +1，旧会话立即退出。", GREEN, PALE_GREEN),
]
for i, (name, desc, color, fill) in enumerate(cards):
    x = 0.62 + i * 4.12
    rect(s, x, 4.4, 3.9, 1.25, fill=fill, radius=0.06)
    text(s, x + 0.22, 4.55, 3.5, 0.28, name, size=10.5, bold=True, color=NAVY)
    text(s, x + 0.22, 4.9, 3.5, 0.65, desc, size=8.8, color=SLATE, line=1.35)

rect(s, 0.62, 5.95, 12.1, 0.7, fill=LIGHT, radius=0.05)
text(s, 0.85, 6.12, 11.6, 0.5,
     "为什么不用数据库事务？验证码、频率计数、token 版本都在 Redis，MySQL 事务管不到；用 Lua 把「读 - 判断 - 写」压成一次执行，才是真的原子。",
     size=9.2, color=SLATE)

# ============================================================
# 11 票据存储
# ============================================================
s = new_slide(idx=11, part=3, kicker="PART 03 · 票据存储",
              title="结项票据：不新增表，直接进对象存储",
              sub="文件与元数据都放 MinIO，业务表只保留 /api/files/{id} 引用")

flow = [
    ("1", "选择文件", "多选，最多 5 张"),
    ("2", "白名单 + 文件头", "JPG / PNG / GIF / WebP / PDF"),
    ("3", "随机对象键", "receipts/{32 位 UUID}.{ext}"),
    ("4", "写对象与元数据", "{id}.{ext} + {id}.json 存 MinIO"),
    ("5", "回写单据", "settlement.attachment_urls"),
]
y = 1.78
for num, name, desc in flow:
    rect(s, 0.62, y, 0.36, 0.36, fill=PALE_BLUE, radius=0.5)
    text(s, 0.62, y + 0.06, 0.36, 0.22, num, size=9.5, bold=True, color=BLUE,
         align=PP_ALIGN.CENTER)
    if num != "5":
        line(s, 0.8, y + 0.36, 0.8, y + 0.62, LIGHT2, 1.25)
    text(s, 1.12, y - 0.03, 3.2, 0.28, name, size=10.5, bold=True, color=NAVY)
    text(s, 1.12, y + 0.28, 3.4, 0.24, desc, size=8.3, color=SLATE)
    y += 0.62

text(s, 0.62, 5.05, 4.3, 0.24, "读取链路", size=8, bold=True, color=MUTED)
text(s, 0.62, 5.3, 4.35, 0.85,
     "GET /api/files/{id}/preview · /download\n校验 UUID → 读元数据 → 鉴权 → 流式返回，Download 头保留原文件名。",
     size=8.3, color=SLATE, line=1.4)

chips = ["≤20MB", "扩展名 + magic", "UUID 防穿越", "原文件名下载"]
cx = 0.62
for c_ in chips:
    cw = 0.3 + len(c_) * 0.085
    chip(s, cx, 6.4, cw, c_, fill=PALE_AMBER, color=AMBER, h=0.3, size=8)
    cx += cw + 0.1

screenshot(s, "27-receipt-preview.png", 5.15, 1.72, 7.55, 4.25,
           caption="图：审批页点击缩略图即可放大预览，并按原文件名下载")

# ============================================================
# 12 前端实现
# ============================================================
s = new_slide(idx=12, part=3, kicker="PART 03 · 前端实现",
              title="前端：页面只编排，组件不发请求",
              sub="MVVM 三层各守边界：组件只展示，页面只编排，请求统一走 api 层")

mv = [
    ("View", ".vue 模板 + Element Plus 组件", BLUE, PALE_BLUE),
    ("ViewModel", "<script setup>：computed / watch / 事件", CYAN, "ECFEFF"),
    ("Model", "Pinia store + api/*.js + request.js", "7C3AED", "F5F3FF"),
    ("后端", "相对路径 /api，Nginx 反向代理", "64748B", LIGHT),
]
y = 1.7
for name, desc, color, fill in mv:
    rect(s, 0.62, y, 4.5, 0.58, fill=fill, line=color, lw=0.9, radius=0.08)
    text(s, 0.8, y + 0.08, 1.25, 0.24, name, size=9.5, bold=True, color=color)
    text(s, 1.9, y + 0.12, 3.1, 0.34, desc, size=7.6, color=SLATE)
    if y < 4:
        line(s, 0.95, y + 0.58, 0.95, y + 0.8, "94A3B8", 1.2, arrow=True)
        line(s, 1.08, y + 0.8, 1.08, y + 0.58, "94A3B8", 1.2, arrow=True)
    y += 0.8

bullets(s, 0.62, 4.92, 4.6, 1.8, [
    ("守卫 5 步：", "public 放行 → 无 token 跳登录带 redirect → fetchMe → meta.roles → 字典预热"),
    ("统一封装：", "baseURL=/api、Token 注入、错误码分流、响应统一解包"),
    ("三态与防重：", "loading / empty / error；提交按钮 loading + disabled"),
], size=8.6, gap=7)

screenshot(s, "25-receipt-upload.png", 5.55, 1.68, 7.15, 4.05,
           caption="图：活动详情页——步骤条、经费明细、审批时间线均按后端状态渲染")

# ============================================================
# 13 统计看板
# ============================================================
s = new_slide(idx=13, part=3, kicker="PART 03 · 数据可视",
              title="统计看板：7 项指标，一条聚合 SQL",
              sub="指标口径写进 SQL，前端只负责展示与筛选")

screenshot(s, "13-statistics-admin.png", 0.62, 1.7, 4.15, 4.5,
           caption="图：管理员统计页（经费使用率 27.75%）")

metrics = [
    ("经费使用率", "SUM(SETTLED.actual) / SUM(club.budget_total)", BLUE),
    ("预算占用率", "在途 approved 之和 / 预算总额", CYAN),
    ("申请通过率", "审核通过数 / 已审核数", "7C3AED"),
    ("平均审批时长", "AVG(提交 → 审核) 小时", AMBER),
    ("社团经费排名", "actual_amount 降序 Top 5", BLUE),
    ("月度活动趋势", "近 6 个月分组，缺失月份补零", GREEN),
    ("状态分布", "COUNT(*) GROUP BY status，10 类补零", "64748B"),
]
y = 1.76
for name, formula, color in metrics:
    rect(s, 5.05, y + 0.08, 0.06, 0.34, fill=color, radius=0.0)
    text(s, 5.22, y, 2.4, 0.28, name, size=10.5, bold=True, color=NAVY)
    text(s, 7.6, y + 0.03, 5.0, 0.28, formula, size=8.3, color=SLATE)
    y += 0.58

rect(s, 5.05, 5.95, 7.6, 0.64, fill=LIGHT, radius=0.05)
text(s, 5.24, 6.1, 7.3, 0.4,
     "同一套接口按角色收敛数据范围：学生只看本人、审核员只看所指导社团、管理员看全平台。",
     size=8.6, color=SLATE)

# ============================================================
# 14 部署交付
# ============================================================
s = new_slide(idx=14, part=4, kicker="PART 04 · 交付与部署",
              title="交付：同一份镜像，Compose 与 K8s 都能跑",
              sub="backend 网络别名 g01-backend 与前端 nginx.conf 的 proxy_pass 保持一致")

def panel_title(x, y, w, t, color):
    rect(s, x, y, 0.06, 0.24, fill=color, radius=0.0)
    text(s, x + 0.16, y - 0.03, w, 0.3, t, size=10.5, bold=True, color=NAVY)

# 左：Compose
rect(s, 0.62, 1.66, 5.9, 3.8, fill=LIGHT, radius=0.05)
panel_title(0.86, 1.84, 4.0, "Compose（单机）", BLUE)
c_boxes = [
    (0.9, 0.5, "宿主 :8081", "只暴露前端", "64748B"),
    (0.9, 0.55, "frontend（g01-web）", "Nginx + 静态产物", CYAN),
    (0.9, 0.55, "backend（g01-api）", "Spring Boot，无状态", BLUE),
]
yy = 2.16
for x, h, name, desc, color in c_boxes:
    rect(s, x, yy, 3.1, h, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.06)
    text(s, x + 0.14, yy + 0.08, 2.8, 0.24, name, size=8.6, bold=True, color=color)
    text(s, x + 0.14, yy + 0.3, 2.8, 0.2, desc, size=7.2, color=MUTED)
    yy += 0.72
line(s, 2.45, 2.66, 2.45, 2.88, "94A3B8", 1.2, arrow=True)
line(s, 2.45, 3.43, 2.45, 3.6, "94A3B8", 1.2, arrow=True)
for i, label in enumerate(["mysql", "redis", "minio*"]):
    bx = 0.9 + i * 1.05
    rect(s, bx, 4.3, 0.95, 0.6, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.06)
    text(s, bx, 4.42, 0.95, 0.22, label, size=7.8, bold=True, color=SLATE,
         align=PP_ALIGN.CENTER)
line(s, 2.45, 4.15, 2.45, 4.3, "94A3B8", 1.2, arrow=True)
text(s, 4.25, 2.3, 2.1, 2.4,
     "同一份镜像\n\nCompose 解析\n网络别名\ng01-backend\n\nK8s 解析\nService 名\ng01-backend",
     size=7.4, color=MUTED, line=1.5)
text(s, 0.9, 5.0, 4.8, 0.4, "g01-net 网络 · mysql-data 命名卷 · healthcheck + depends_on",
     size=7.2, color=MUTED)
text(s, 0.9, 5.26, 4.8, 0.2, "* minio 为可选 profile，默认用宿主机 MinIO", size=6.8, color=MUTED)

# 右：K8s
rect(s, 6.85, 1.66, 5.85, 3.65, fill=LIGHT, radius=0.05)
panel_title(7.09, 1.84, 4.0, "Kubernetes（集群）", "7C3AED")
rect(s, 7.13, 2.16, 2.1, 0.5, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.06)
text(s, 7.13, 2.26, 2.1, 0.24, "Ingress  g01.course.local", size=7.4, bold=True,
     color=SLATE, align=PP_ALIGN.CENTER)
rect(s, 7.13, 2.95, 2.55, 0.62, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.06)
text(s, 7.27, 3.03, 2.3, 0.22, "frontend ×2", size=8.6, bold=True, color=CYAN)
text(s, 7.27, 3.27, 2.3, 0.2, "/healthz 双探针", size=7, color=MUTED)
rect(s, 9.9, 2.95, 2.55, 0.62, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.06)
text(s, 10.04, 3.03, 2.3, 0.22, "backend ×2", size=8.6, bold=True, color=BLUE)
text(s, 10.04, 3.27, 2.3, 0.2, "三探针 · requests 250m", size=7, color=MUTED)
chip(s, 10.04, 3.66, 1.55, "HPA 2 → 4", fill="F5F3FF", color="7C3AED", h=0.28, size=7.5)
line(s, 8.18, 2.66, 8.18, 2.95, "94A3B8", 1.2, arrow=True)
line(s, 8.18, 2.66, 11.17, 2.66, "94A3B8", 1.2)
line(s, 11.17, 2.66, 11.17, 2.95, "94A3B8", 1.2, arrow=True)

k_stores = [("mysql 1 + PVC 5Gi", "Retain / g01-local"), ("minio 1 + PVC", "票据对象存储"),
            ("redis 1", "布隆过滤器 / 锁")]
for i, (name, desc) in enumerate(k_stores):
    bx = 7.13 + i * 1.87
    rect(s, bx, 4.28, 1.75, 0.62, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.06)
    text(s, bx + 0.1, 4.35, 1.6, 0.2, name, size=7.1, bold=True, color=SLATE)
    text(s, bx + 0.1, 4.57, 1.6, 0.2, desc, size=6.5, color=MUTED)
text(s, 7.13, 4.98, 5.2, 0.2, "backend 通过 Service DNS 访问：g01-mysql / g01-minio / g01-redis",
     size=6.8, color=MUTED)

# 底部事实
facts = [("10 个清单 / 17 个对象", "含 MinIO 与 Redis"), ("32 项清单断言", "check-k8s.mjs"),
         ("三探针 + 资源限额", "startup / readiness / liveness"), ("镜像 tag v1 / v2", "全仓无 latest")]
fx = 0.62
for name, desc in facts:
    rect(s, fx, 5.55, 2.9, 0.72, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.05)
    text(s, fx + 0.14, 5.63, 2.6, 0.24, name, size=8.4, bold=True, color=BLUE_D)
    text(s, fx + 0.14, 5.9, 2.6, 0.22, desc, size=7.2, color=MUTED)
    fx += 3.0

# ============================================================
# 15 故障演练
# ============================================================
s = new_slide(idx=15, part=4, kicker="PART 04 · 故障演练",
              title="故障演练 INC-G01-001：一条可复盘的失败链",
              sub="组号 01 → 01 mod 5 = 1 → F1 应用启动故障（CrashLoopBackOff）")

chain = [
    ("注入", "DB_HOST 改为\ng01-mysql-x", RED, PALE_RED),
    ("假启动", "进程 4.6s 启动成功\n/api/health 503", AMBER, PALE_AMBER),
    ("业务失败", "登录 50000\nCommunications link failure", RED, PALE_RED),
    ("探针失败", "liveness 持续 503\n容器重启 → CrashLoop", RED, PALE_RED),
    ("恢复", "改回正确 DB_HOST\n健康 200 · 登录 200", GREEN, PALE_GREEN),
]
x = 0.62
for i, (tag, desc, color, fill) in enumerate(chain):
    rect(s, x, 1.95, 2.2, 1.1, fill=fill, line=color, lw=1.0, radius=0.08)
    text(s, x + 0.14, 2.03, 1.9, 0.22, tag, size=8, bold=True, color=color)
    text(s, x + 0.14, 2.3, 1.95, 0.66, desc, size=7.6, color=SLATE, line=1.35)
    if i < 4:
        line(s, x + 2.2, 2.5, x + 2.44, 2.5, color, 1.6, arrow=True)
    x += 2.44

text(s, 0.62, 3.25, 12.1, 0.3, "为什么进程能启动？Hikari 连接池懒初始化：启动不建连，首次访问才失败。",
     size=8.6, color=MUTED)

prev = [
    ("startupProbe", "给慢启动留窗口，避免把“还在启动”误判为“已经挂了”。", BLUE, PALE_BLUE),
    ("健康检查含 DB", "/api/health 同时探测数据库，Pod 不会“假健康”。", CYAN, "ECFEFF"),
    ("发布前断言 + 配置分离", "check-k8s 断言 DB_HOST 必须是 g01-mysql；改配置不用重建镜像。", GREEN, PALE_GREEN),
]
for i, (name, desc, color, fill) in enumerate(prev):
    x = 0.62 + i * 4.12
    rect(s, x, 3.75, 3.9, 1.2, fill=fill, radius=0.06)
    text(s, x + 0.22, 3.88, 3.4, 0.26, name, size=10, bold=True, color=NAVY)
    text(s, x + 0.22, 4.2, 3.45, 0.65, desc, size=8.4, color=SLATE, line=1.4)

rect(s, 0.62, 5.3, 12.1, 1.0, fill=LIGHT, radius=0.05)
text(s, 0.85, 5.45, 11.6, 0.72,
     "证据边界：开发机没有 K8s 集群，CrashLoopBackOff 截图无法采集。上面的故障链是用同一份 jar 在本机真实复现的"
     "（同样的错误配置、同样的异常、同样的 503）；集群侧复核命令写在 docs/incident-record.md，未伪造任何截图。",
     size=8.4, color=SLATE, line=1.5)

# ============================================================
# 16 测试与验收
# ============================================================
s = new_slide(idx=16, part=4, kicker="PART 04 · 测试验收",
              title="213 项断言，全部来自真实运行",
              sub="单元、接口、浏览器端到端、清单校验四层，每一层都有可复跑的命令")

cards = [
    ("18", "后端单元测试"), ("42", "接口冒烟"), ("24", "前端 E2E"), ("11", "注册 E2E"),
    ("16", "三角色注册"), ("11", "忘记密码"), ("28", "密码重置安全"), ("20", "票据接口"),
    ("11", "票据 UI"), ("32", "K8s 清单"),
]
for i, (v, lab) in enumerate(cards):
    x = 0.62 + (i % 5) * 2.44
    y = 1.72 + (i // 5) * 1.5
    rect(s, x, y, 2.3, 1.3, fill=LIGHT, radius=0.06)
    text(s, x + 0.18, y + 0.16, 1.9, 0.5, v, size=26, bold=True, color=BLUE)
    text(s, x + 0.18, y + 0.78, 1.95, 0.4, lab, size=8.6, color=SLATE)

text(s, 0.62, 4.72, 5.0, 0.26, "测试中发现并修复的真实缺陷", size=9, bold=True, color=NAVY)
defects = [
    ("结项传 PASS 返回 40001", "ActionEnum 只有 APPROVE / REJECT", "兼容 PASS / REJECT"),
    ("通过率恒为 100%", "预设时间范围把未来活动过滤", "范围只限制下界"),
    ("截图抓到上一页面", "transition 未结束就截图", "等特征选择器 + 400ms"),
]
for i, (sym, cause, fix) in enumerate(defects):
    x = 0.62 + i * 4.12
    rect(s, x, 5.0, 3.9, 1.0, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.05)
    text(s, x + 0.16, 5.08, 3.6, 0.24, sym, size=8.4, bold=True, color=RED)
    text(s, x + 0.16, 5.34, 1.85, 0.55, cause, size=7.2, color=MUTED, line=1.35)
    text(s, x + 2.05, 5.34, 1.7, 0.55, "→ " + fix, size=7.2, color=GREEN, line=1.35)

text(s, 0.62, 6.28, 12.1, 0.5,
     "无 Docker 守护进程、无 K8s 集群：容器构建与集群部署的运行期证据未采集，已在 evidence/ 中标注待补采命令与预期输出。",
     size=8.4, color=MUTED)

# ============================================================
# 17 三人分工
# ============================================================
s = new_slide(idx=17, part=5, kicker="PART 05 · 团队分工",
              title="三人分工：每人都有前端、后端与部署交付",
              sub="按「后端核心 / 前端与统计 / 数据与流程保障」三条主线划分，共同对结果负责")

rows = [
    ["陈俊哲\n（组长）", "后端与部署",
     "10 状态状态机与经费事务\nJWT 鉴权与接口级角色校验\nK8s 清单、发布回滚与 HPA",
     "ActivityServiceImpl\nClubMapper 原子扣减\nsecurity/*、k8s/ 10 个清单"],
    ["包博文", "前端与统计",
     "10 个路由页面、10 个组件\n统计看板 7 项指标\nCompose / Nginx 编排",
     "request.js、guard.js\n3 个 Pinia store\nStatistics Service、compose.yaml"],
    ["余海翔", "数据与流程保障",
     "8 表设计与种子数据\n三个审批页 + 账号安全链路\n票据存储、故障演练与文档",
     "schema.sql、seed.sql\nPasswordReset、FileService\nincident-record.md"],
]
table(s, ["成员", "角色", "主要负责", "关键交付"], rows, 0.62, 1.68, 12.1, 4.2,
      widths=[1.55, 2.35, 4.35, 3.85], fs=9.2, hfs=9.5, row_h=[0.42, 1.26])

facts = [("134", "主责文件"), ("16,764", "主责代码行"), ("213", "测试断言"), ("10", "份文档")]
for i, (v, lab) in enumerate(facts):
    x = 0.62 + i * 3.05
    text(s, x, 6.02, 2.8, 0.42, v, size=19, bold=True, color=BLUE)
    text(s, x, 6.42, 2.8, 0.22, lab, size=8.4, color=MUTED)

# ============================================================
# 18 分工明细与答辩安排
# ============================================================
s = new_slide(idx=18, part=5, kicker="PART 05 · 答辩安排",
              title="谁做了什么，谁讲哪一段",
              sub="每人负责一条主线，答辩按「讲清楚为什么」而不是「念功能」来分配")

people = [
    ("陈俊哲", "后端与部署", BLUE, PALE_BLUE,
     [("前端", "活动详情页与状态时间线"),
      ("后端", "状态机、经费事务、JWT"),
      ("部署", "K8s 清单、发布回滚、HPA"),
      ("测试", "check-k8s 32 项断言")]),
    ("包博文", "前端与统计", CYAN, "ECFEFF",
     [("前端", "10 个页面、10 个组件、3 个 store"),
      ("后端", "统计 7 项指标聚合 SQL"),
      ("部署", "compose.yaml、nginx.conf"),
      ("测试", "ui-smoke 24 + 票据 UI 11")]),
    ("余海翔", "数据与流程保障", "7C3AED", "F5F3FF",
     [("前端", "三个审批页、注册 / 找回密码"),
      ("后端", "8 张表、30 个接口、账号安全"),
      ("部署", "initdb ConfigMap、F1 演练"),
      ("测试", "接口 42、账号与票据 86、单测 18")]),
]
for i, (name, role, color, fill, rows_) in enumerate(people):
    x = 0.62 + i * 4.12
    rect(s, x, 1.66, 3.88, 2.55, fill=fill, radius=0.06)
    text(s, x + 0.22, 1.8, 2.6, 0.3, name, size=13, bold=True, color=NAVY)
    text(s, x + 0.22, 2.12, 3.4, 0.22, role, size=8.4, bold=True, color=color)
    yy = 2.44
    for label, desc in rows_:
        text(s, x + 0.22, yy, 0.55, 0.2, label, size=7.2, bold=True, color=MUTED)
        text(s, x + 0.8, yy - 0.01, 2.95, 0.2, desc, size=7.3, color=SLATE)
        yy += 0.42

text(s, 0.62, 4.42, 6.0, 0.26, "答辩安排（约 18 分钟）", size=9, bold=True, color=NAVY)
plan = [
    ("开场与选题", "陈俊哲", "2′"), ("架构与后端", "陈俊哲", "4′"), ("前端与演示", "包博文", "4′"),
    ("数据与安全", "余海翔", "3′"), ("故障与测试", "余海翔", "2′"), ("总结与问答", "全员", "3′"),
]
for i, (seg, who, dur) in enumerate(plan):
    x = 0.62 + i * 1.98
    rect(s, x, 4.72, 1.86, 0.8, fill=WHITE, line=LIGHT2, lw=0.9, radius=0.05)
    text(s, x + 0.12, 4.8, 1.6, 0.22, seg, size=8.2, bold=True, color=NAVY)
    text(s, x + 0.12, 5.06, 1.0, 0.22, who, size=7.6, color=SLATE)
    text(s, x + 1.35, 5.06, 0.4, 0.22, dur, size=8, bold=True, color=BLUE)
text(s, 0.62, 5.85, 12.1, 0.28,
     "现场演示路径：登录 → 发起申请 → 审核 → 经费审批 → 开始 / 结项 → 统计看板。",
     size=8.4, color=SLATE)
text(s, 0.62, 6.15, 12.1, 0.28,
     "演示账号：student01 / teacher01 / admin01，密码 123456；Admin 可现场审批，学生端实时看到状态变化。",
     size=8.4, color=MUTED)

# ============================================================
# 19 项目亮点
# ============================================================
s = new_slide(idx=19, part=5, kicker="PART 05 · 项目亮点",
              title="五个可复用的工程经验",
              sub="不是“用了什么技术”，而是“为什么这样设计、怎么验证")

high = [
    ("01", "状态机是唯一事实来源", "13 条流转全部收敛到 transition()，非法组合统一 40900；每次流转写 status_log，详情页可回放。", BLUE),
    ("02", "并发控制落在数据库层", "条件更新 + 乐观锁 + 唯一索引三道防线，业务层不依赖 synchronized。", CYAN),
    ("03", "权限做两层，前端只做体验", "接口级注解 + 数据级 Service 判定；改 URL 或 Postman 直调都会被拦。", "7C3AED"),
    ("04", "账号安全闭环", "布隆过滤器初筛、分布式锁防重、Lua 原子计数、token 版本号失效。", GREEN),
    ("05", "交付可验证", "镜像、清单、脚本、证据四件套；每个结论都能用一条命令复跑。", AMBER),
]
y = 1.66
for num, name, desc, color in high:
    rect(s, 0.62, y, 12.1, 0.86, fill=WHITE if int(num) % 2 else LIGHT, line=LIGHT2,
         lw=0.75, radius=0.05)
    text(s, 0.82, y + 0.2, 0.6, 0.4, num, size=13, bold=True, color=color)
    text(s, 1.48, y + 0.12, 4.2, 0.28, name, size=11.5, bold=True, color=NAVY)
    text(s, 5.5, y + 0.14, 7.0, 0.6, desc, size=8.8, color=SLATE, line=1.35)
    y += 0.95

# ============================================================
# 20 不足与展望
# ============================================================
s = new_slide(idx=20, part=5, kicker="PART 05 · 不足与展望",
              title="边界说清楚，下一步才走得稳",
              sub="环境限制没有绕过去，也没有用截图凑证据")

rect(s, 0.62, 1.66, 5.9, 3.9, fill=PALE_AMBER, radius=0.05)
text(s, 0.86, 1.82, 4.0, 0.28, "现在的边界", size=9.5, bold=True, color=AMBER)
bullets(s, 0.86, 2.2, 5.4, 2.2, [
    ("容器与集群：", "开发机无 Docker 守护进程、无 K8s 集群，运行期证据待补采"),
    ("短信通道：", "默认 log 模式，生产需接入 http / aliyun-pnvs"),
    ("对象存储：", "MinIO 单机单副本，生产需多副本或云 OSS"),
    ("统计：", "同步聚合 SQL，数据量上来后需要预聚合"),
], size=8.8, gap=10, marker_color=AMBER, marker="×")
line(s, 0.86, 4.55, 6.28, 4.55, "EADFC8", 0.75)
text(s, 0.86, 4.68, 5.3, 0.7,
     "已完成的替代验证：compose config 通过、32 项清单断言、dev/prod 双 profile 启动健康。",
     size=7.8, color=AMBER, line=1.45)

rect(s, 6.82, 1.66, 5.9, 3.9, fill=PALE_BLUE, radius=0.05)
text(s, 7.06, 1.82, 4.0, 0.28, "下一步", size=9.5, bold=True, color=BLUE)
bullets(s, 7.06, 2.2, 5.4, 2.2, [
    ("集群实测：", "minikube 上跑通发布 / 回滚 / HPA 压测并补采证据"),
    ("真实短信：", "切换 SMS_PROVIDER，接入验证码模板与签名"),
    ("存储与报表：", "对象存储多副本 + 统计预聚合 / 异步报表"),
    ("预算治理：", "引入预算年度、额度结转与超支预警"),
], size=8.8, gap=10, marker_color=BLUE, marker="→")
line(s, 7.06, 4.55, 12.48, 4.55, "CFE0F5", 0.75)
text(s, 7.06, 4.68, 5.3, 0.7,
     "验收口径：每项能力都要有一条可复跑的命令与对应证据文件，先能复现，再谈完成。",
     size=7.8, color=BLUE_D, line=1.45)

rect(s, 0.62, 5.78, 12.1, 0.8, fill=NAVY, radius=0.05)
text(s, 0.92, 5.98, 11.5, 0.4,
     "结论：核心流程、异常分支与账号 / 票据链路已完成闭环；工程化边界如实标注，没有把“未执行”包装成“已通过”。",
     size=9.2, bold=True, color=WHITE)

# ============================================================
# 21 致谢
# ============================================================
s = prs.slides.add_slide(BLANK)
bg(s, NAVY)
rect(s, 9.6, -1.2, 5.2, 5.2, fill=NAVY2, radius=0.5)
rect(s, -1.4, 5.2, 4.6, 4.0, fill=NAVY2, radius=0.5)
text(s, 0.9, 1.55, 7.0, 0.4, "THANK YOU", size=11, bold=True, color="38BDF8")
text(s, 0.9, 1.95, 8.0, 1.1, "谢谢聆听", size=46, bold=True, color=WHITE)
text(s, 0.9, 3.05, 8.2, 0.5, "欢迎提问与指正", size=18, color="CBD5E1")
rect(s, 0.9, 3.85, 1.2, 0.05, fill=BLUE, radius=0.0)
text(s, 0.9, 4.1, 6.0, 0.3, "答辩人：陈俊哲　包博文　余海翔", size=12, bold=True, color=WHITE)
text(s, 0.9, 4.5, 6.0, 0.3, "组号 G01　|　2026 年 12 月", size=10, color="94A3B8")

rect(s, 7.9, 4.05, 4.6, 2.25, fill=NAVY2, line="26354F", lw=1.0, radius=0.05)
text(s, 8.15, 4.2, 4.1, 0.24, "现场演示", size=8.5, bold=True, color="38BDF8")
text(s, 8.15, 4.5, 4.2, 0.28, "http://localhost:8081", size=10.5, bold=True, color=WHITE)
text(s, 8.15, 4.88, 4.2, 0.8,
     "管理员：admin01 / 123456\n审核员：teacher01 / 123456\n学生：student01 / 123456",
     size=8.5, color="CBD5E1", line=1.5)
text(s, 8.15, 5.88, 4.2, 0.26, "四服务 + 可选 MinIO · 一条命令启动", size=7.6, color="64748B")

# ============================================================

prs.save(OUT)
print("saved:", OUT)
print("slides:", len(prs.slides))
print("size:", os.path.getsize(OUT))
