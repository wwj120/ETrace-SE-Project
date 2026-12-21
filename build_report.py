"""Generate a sanitised Surefire report. Never modify the source reports or the RTM."""
from collections import Counter
from pathlib import Path
import argparse
import re
import shutil
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parent
DOCS = ROOT / "docs"
TITLE = "面向居民电子废弃物的上门回收与全链路溯源系统"
MEMBERS = ("202400300161王文佳", "202400300206许宜菲", "202400300166曾睿嘉", "202400300183吴晶晶")


def report():
    plan = (ROOT / "04-测试计划.md").read_text(encoding="utf-8-sig")
    entries = re.findall(r"^\| (TC-[FN]-\w+) \| (.*?) \| (P[01]) \|", plan, re.M)
    cases = {case: (title, rank) for case, title, rank in entries}
    if not cases or len(cases) != len(entries):
        raise ValueError("测试计划为空或编号重复")
    suites = {}
    rows = []
    for path in sorted((ROOT / "backend/target/surefire-reports").glob("TEST-*.xml")):
        suite = ET.parse(path).getroot()
        name = suite.attrib["name"].split(".")[-1]
        tests = suite.findall("testcase")
        if name in suites or not tests or len(tests) != int(suite.attrib["tests"]):
            raise ValueError(f"{name} 测试记录不完整或重复")
        if any(int(suite.attrib[k]) for k in ("errors", "failures", "skipped")):
            raise ValueError(f"{name} 存在失败、错误或跳过项")
        for test in tests:
            if any(test.find(k) is not None for k in ("failure", "error", "skipped")):
                raise ValueError(test.attrib["name"])
            method = test.attrib["name"]
            if name == "AcceptanceTest":
                method = method.replace("_", "-")
                title, rank = cases.pop(method)
            else:
                title, rank = name, "单测"
            rows.append(f'| {method} | {rank} | {title} | {test.attrib["time"]} | 通过 |')
        suites[name] = (len(tests), suite.attrib["time"])
    expected = {"AcceptanceTest", "OrderFSMAndRiskGateTest", "CollectAppTest"}
    if cases or not expected.issubset(suites):
        raise ValueError("测试套件或验收编号缺失。请先运行 Maven clean verify")
    counts = Counter(rank for _, _, rank in entries)
    lines = ["# ETrace 后端回归结果", "",
             f"共 {len(rows)} 项通过，其中 P0 验收 {counts['P0']} 项，P1 验收 {counts['P1']} 项。失败、错误和跳过均为 0。",
             "统计取自 Maven Surefire XML，TC-F-070 为可选扩展，未进入自动化测试集。浏览器验收另见《联调记录》。",
             "", "| 测试集 | 方法数 | 套件用时（秒） |", "|---|---:|---:|"]
    lines += [f"| {name} | {n} | {time} |" for name, (n, time) in suites.items()]
    lines += ["", "| 编号或方法 | 分组 | 核对内容或套件 | 秒 | 结果 |", "|---|---|---|---:|---|", *rows]
    (DOCS / "回归结果.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def package():
    folder = DOCS / "个人提交"
    folder.mkdir(exist_ok=True)
    for member in MEMBERS:
        shutil.copyfile(DOCS / (TITLE + ".docx"), folder / (member + TITLE + ".docx"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--package", action="store_true", help="按四人的学号姓名复制正式总报告")
    if parser.parse_args().package:
        package()
    else:
        report()
