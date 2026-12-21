"""Run after mvn -f backend/pom.xml test. Requires python-docx, Pillow and optionally Word + pywin32."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
from docx import Document
from docx.shared import Cm, Pt
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from PIL import Image, ImageDraw, ImageFont

root = Path(__file__).resolve().parent
out = root / 'docs'
out.mkdir(exist_ok=True)
reports = root / 'backend/target/surefire-reports'
xml = ET.parse(reports / 'TEST-com.etrace.AcceptanceTest.xml').getroot()
from datetime import datetime
date = datetime.fromtimestamp((reports / 'TEST-com.etrace.AcceptanceTest.xml').stat().st_mtime).date().isoformat()
results = {t.attrib['name'].replace('_','-'):t for t in xml.findall('testcase')}
if any(t.find(k) is not None for t in results.values() for k in ('failure','error','skipped')):
    raise SystemExit('Acceptance suite not green')

def file(n):
    return next(root.glob(f'{n}-*.md'))

def read(n):
    return file(n).read_text(encoding='utf-8-sig')

plan = read('04')
cases = re.findall(r'^\| (TC-[FN]-\w+) \| (.*?) \| (P[01]) \|',plan,re.M)
assert len(cases)==25 and set(results)=={c for c,_,_ in cases}
img = Image.new('RGB',(1500,1040),'#102032')
draw = ImageDraw.Draw(img)
font = ImageFont.truetype('C:/Windows/Fonts/msyh.ttc',26)
draw.text((42,32),'ETrace  /  JUnit · Maven Surefire     '+date+'     H2 (MySQL mode)',font=font)
for i,(case,title,priority) in enumerate(sorted(cases,key=lambda c:c[2])):
    y = 96+i*35
    draw.text((42,y),priority+'   '+case,font=font,fill='#89cafa')
    draw.text((310,y),title[:36],font=font)
    draw.text((1280,y),'PASS  '+results[case].attrib['time']+'s',font=font,fill='#61e8b8')
img.save(root/'assets/fig-test-06-p0-pass.png')
plan = plan.replace('**V1.2**','**V1.3**').replace('V1.2 Locked','V1.3').replace('BR-01~10','BR-01~12').replace('无 RiskAcknowledgement；已或未居民确认均可测「缺 Ack」','已完成居民交接确认（residentConfirmedAt ≠ null）；无 RiskAcknowledgement').replace('主路径事件数=迁移数且顺序正确','迁移事件与非迁移审计事件按序核对').replace('Outbound→Received→','Outbound→ReceivedByRecycler→').replace('每步+1 事件；from/to 与 status 轨迹一致','事件总数 = 合法状态迁移次数 + 非迁移审计事件数（如 RISK_ACKNOWLEDGED）；含建单、发证共 8 条，逐条核对 from/to').replace('去 Created','建单即 Scheduled')
summary = f'''## 5 测试执行结果摘要

{date}，基于 dev 70f7274 及 D 分支建单响应修复。JDK 21、Spring Boot 3.3.5、MockMvc、JPA、Flyway、H2（MySQL 兼容模式）。在项目根目录执行 `mvn -f backend/pom.xml test`，报告位于 backend/target/surefire-reports。数据库隔离于开发环境，未验证独立 MySQL 的锁行为。

| 级别 | 总数 | 通过 | 失败 | 通过率 |
|---|---|---|---|---|
| P0 | 18 | 18 | 0 | 100% |
| P1 | 7 | 7 | 0 | 100% |
| P2 | 1 | — | — | N/A（可选 AI 扩展） |

首轮 35 项中 TC-F-001 返回 200，契约要求 201。OrderController.create 明确指定 CREATED 后复测，25 项验收和原有 10 项单测均通过，0 错误、0 跳过。图 6-1 为 Surefire XML 渲染的结果明细。

- TC-F-003：两个并发事务争用最后一个名额，成功一单，另一单 SLOT_FULL；数据库仅一条订单，再请求返回 409。
- TC-F-020：交接后未做风险确认，揽收返回 409 RISK_GATE_BLOCKED，数据库仍为 Assigned，事件未增加。
- TC-N-003：向 ledger.append 注入异常，事务外查询状态和事件未变；恢复真实写入后同单成功揽收。
- TC-F-022：核对 RiskAckDialog.vue 文案及 v1.0 和数据库版本。023、060 直接调整测试库验证配置生效，未覆盖管理页面操作。图 5 系列为成员 C 演示材料，未作为 Java 端到端联调证据。

## 6 变更记录'''
plan = re.sub(r'## 5 .*?## 6 变更记录|## 5 变更记录',lambda _:summary,plan,flags=re.S)
file('04').write_text(plan,encoding='utf-8')
rtm = read('08').replace('V1.2（随基线锁定）','V1.3（服务端验收）').replace('（无 Created）','（建单即 Scheduled）').replace('- [ ] 所有 Must','- [x] 所有 Must').replace('- [ ] 亮点相关','- [x] 亮点相关')
lines=[]
for line in rtm.splitlines():
    if line.startswith('| REQ-F-'):
        fields=line.split('|')
        ids=fields[4].strip().replace('/','/TC-F-').split('/')
        if ids == ['TC-F-070']:
            fields[5:7]=[' N/A（Could 扩展） ',' — ']
        else:
            assert set(ids)<=set(results),ids
            fields[5:7]=[' Pass ',f' {date} ']
        line='|'.join(fields)
    lines.append(line)
rtm='\n'.join(lines).split('## 5 执行边界')[0].rstrip()+f'''

## 5 执行边界

{date}：功能结果按 04 §5 的服务端及配置检查口径记录。TC-N-003、004、005 均 Pass；N-007 对应的品类变更通过。性能、页面走查、独立 MySQL 与浏览器联调不纳入本次结论。
'''
file('08').write_text(rtm,encoding='utf-8')
review=read('06').replace('RTM 全 Pass 回填','RTM 实测回填').replace('测试计划 | V1.2（随用例编号微调） | 随基线','测试计划 | V1.3 | 已回归').replace('RTM | V1.2 | 结构锁定；结果列待测','RTM | V1.3 | 23 项通过，1 项可选')
review=review.split('## 4 AI')[0]+'''## 4 AI 使用与审核记录

| 日期 | 任务摘要 | 产出及局限 | 核对结论 | 责任人 |
|---|---|---|---|---|
| 2026-10-12 | 文档起草与审稿消缺 | 基线结构与意见整理 | 原记录：人工审定纳入基线 | 课设组 |
| 2026-12-21 | 按 D 手册检查用例 | 示例为 14 条，计划实际为 18 条 P0 | 以唯一用例编号统计，待本人复核 | D |
| 2026-12-21 | 对照契约生成自动化测试 | 原接口假定与实际工程不同，采用 MockMvc 和真实 JPA | 首轮暴露 200 与 201 偏差，修复后全套通过，待本人复核 | D |
| 2026-12-21 | 汇总测试及合稿 | 不应将 H2 或演示图视作独立 MySQL 联调 | 标明环境和证据来源，待本人校对 | D |

## 5 '''+review.split('## 5 ',1)[1].split('## 6 ')[0]+'''## 6 协作平台过程证据

仓库：https://github.com/wwj120/ETrace-SE-Project 。2026-12-21 核对本地 Git 历史：

| 交付 | 合并记录 | 依据 |
|---|---|---|
| 前端与图件 | c67b1ff | https://github.com/wwj120/ETrace-SE-Project/pull/2 |
| 业务后端联调 | 70f7274 | https://github.com/wwj120/ETrace-SE-Project/pull/4 |

未提供独立看板截图及最终标签证据。
'''
file('06').write_text(review,encoding='utf-8')

doc=Document()
sec=doc.sections[0]
sec.page_width,sec.page_height=Cm(21),Cm(29.7)
sec.left_margin=sec.right_margin=Cm(2.3)
style=doc.styles['Normal']
style.font.name='Calibri'
style.font.size=Pt(12)
style.element.rPr.rFonts.set(qn('w:eastAsia'),'宋体')
style.paragraph_format.line_spacing=1.25
style.paragraph_format.space_after=Pt(4)

def field(p,code):
    el=OxmlElement('w:fldSimple')
    el.set(qn('w:instr'),code)
    p._p.append(el)

def clean(s):
    return re.sub(r'<br\s*/?>','\n',s.strip().replace('**','').replace('`','').replace('Created','冗余初态'))

def render(text):
    text=re.sub(r'```(?:mermaid|plantuml).*?```','',text,flags=re.S)
    table=None
    code=False
    for line in text.splitlines():
        s=line.strip()
        if s.startswith('```'):
            code=not code
        elif code:
            doc.add_paragraph().add_run(line).font.size=Pt(9)
        elif s.startswith('|'):
            if re.fullmatch('[| :\\-]+',s): continue
            cells=re.split(r'(?<!\\)\|',s[1:].rstrip('|'))
            first=table is None
            if first:
                table=doc.add_table(rows=0,cols=len(cells))
                table.style='Table Grid'
            row=table.add_row()
            props=row._tr.get_or_add_trPr()
            props.append(OxmlElement('w:cantSplit'))
            if first: props.append(OxmlElement('w:tblHeader'))
            for cell,value in zip(row.cells,cells):
                run=cell.paragraphs[0].add_run(clean(value))
                run.font.size=Pt(9)
                run.bold=first
                if first:
                    bg=OxmlElement('w:shd')
                    bg.set(qn('w:fill'),'DCEAF6')
                    cell._tc.get_or_add_tcPr().append(bg)
        else:
            table=None
            if not s or s=='---' or s.startswith('!['): continue
            if s.startswith('#'):
                doc.add_heading(clean(s.lstrip('#')),3 if s.startswith('###') else 2)
            else: doc.add_paragraph(clean(s.lstrip('> ')))

field(sec.footer.paragraphs[0],'PAGE')
sec.header.paragraphs[0].text='ETrace    /    软件工程课程设计                                     V1.3  ·  团队校样'
title='面向居民电子废弃物的上门回收与全链路溯源系统'
doc.add_heading(title,0)
doc.add_paragraph('软件工程课程设计   ① 全过程类 + ⑥ AI 辅助    '+date)
doc.add_paragraph('https://github.com/wwj120/ETrace-SE-Project')
people=review.split('## 2 ')[0]
render('\n'.join(s for s in people.splitlines() if s.startswith('|')))
doc.add_page_break()
doc.add_heading('目录',0)
field(doc.add_paragraph(),r'TOC \o "1-2" \h \z \u')
doc.add_page_break()
doc.add_heading('图件索引',0)
field(doc.add_paragraph(),r'TOC \t "Caption,1" \h')
doc.add_heading('证据导航',0)
nav=[s for s in read('00A').splitlines() if s.startswith('|')]
render('\n'.join(nav))
chapters=[('引言与项目计划',['00','01']),('软件需求规格说明',['02']),('系统概要与详细设计',['03']),('工程亮点与方案对比',['07']),('原型实现与运行演示',['05','12A']),('系统测试与需求追溯',['04','08']),('评审与协作记录',['06']),('总结与体会',['12'])]
figs={2:['uml-01'],3:['uml-07','uml-02','uml-03','uml-04','uml-05','uml-06'],5:['ui-01','ui-02','ui-03a','ui-03b','ui-04','ui-05'],6:['test-06']}
labels=iter('用例图 系统部署 状态迁移 领域类图 揽收时序 门禁拦截时序 实体关系 居民预约 风险拦截 风险确认 揽收成功 监管链 回收凭证 验收用例结果（Surefire数据）'.split())
for i,(heading,parts) in enumerate(chapters,1):
    doc.add_page_break()
    doc.add_heading(f'第 {i} 章  {heading}',1)
    for part in parts:
        render('## 2 '+review.split('## 2 ',1)[1] if part=='06' else read(part))
    for j,prefix in enumerate(figs.get(i,[]),1):
        path=next((root/'assets').glob('fig-'+prefix+'-*.png'))
        pic=doc.add_picture(str(path),width=Cm(16))
        if pic.height>Cm(19):
            pic.width=int(pic.width*Cm(19)/pic.height)
            pic.height=Cm(19)
        doc.paragraphs[-1].paragraph_format.keep_with_next=True
        idx=['1','2','3a','3b','4','5'][j-1] if i==5 else str(j)
        doc.add_paragraph(f'图 {i}-{idx}  '+next(labels),'Caption')
output=out/('202400300183吴晶晶'+title+'.docx')
doc.save(output)
print(output,len(Document(output).inline_shapes),'figures')

if __import__('sys').platform == 'win32':
    import win32com.client as com
    word = com.DispatchEx('Word.Application')
    word.Visible = False
    word.DisplayAlerts = 0
    try:
        book = word.Documents.Open(str(output))
        book.Fields.Update()
        for _ in range(3):
            book.Repaginate()
            starts = []
            cursor = book.Tables(2).Range.End
            for i,(heading,_) in enumerate(chapters,1):
                area = book.Range(cursor,book.Content.End)
                if not area.Find.Execute(FindText=f'第 {i} 章  {heading}',Wrap=0):
                    raise ValueError(heading)
                starts.append(area.Information(3))
                cursor = area.End
            starts.append(book.ComputeStatistics(2)+1)
            def pages(indices):
                return '、'.join(str(starts[n-1])+'–'+str(starts[n]-1) for n in indices)
            for row,indices in enumerate([[1,2,4,8],[3,5],[2,3,5],[6,7]],2):
                book.Tables(1).Cell(row,5).Range.Text = pages(indices)
            nav_table = book.Tables(2)
            for row,value in enumerate([pages([2]),pages([3]),pages([4]),pages([5,6]),pages([7]),'1'],2):
                if row<=nav_table.Rows.Count:
                    nav_table.Cell(row,nav_table.Columns.Count).Range.Text=value
            for toc in book.TablesOfContents:
                toc.UpdatePageNumbers()
        print('Chapter pages:', starts, 'TOCs:', book.TablesOfContents.Count)
        book.Save()
        book.Close(False)
    finally:
        word.Quit(False)
