#!/usr/bin/env python3
"""Turns JaCoCo's coverage report into Cobertura's format, the only one GitHub takes.

Usage, from the top of the repository: cobertura.py <jacoco.xml> <source folder> <cobertura.xml>
"""
import os
import sys
import xml.etree.ElementTree as ET


def rate(covered, missed):
    return f"{covered / (covered + missed):.4f}" if covered + missed else "1"


def convert(report, sources):
    # JaCoCo marks generated code and lines without a number; only files of the repository are kept.
    packages = ET.Element("packages")
    all_lines = [0, 0]
    all_branches = [0, 0]
    for package in report.iter("package"):
        name = package.get("name")
        classes = None
        for source in package.findall("sourcefile"):
            path = f"{sources}/{name}/{source.get('name')}"
            lines = source.findall("line")
            if not lines or not os.path.isfile(path):
                continue
            if classes is None:
                classes = ET.SubElement(ET.SubElement(packages, "package", name=name.replace("/", "."), complexity="0"), "classes")
                in_package = [0, 0], [0, 0]
            in_file = [0, 0], [0, 0]
            out = ET.Element("lines")
            for line in lines:
                hit = int(line.get("ci")) > 0
                taken, missed = int(line.get("cb")), int(line.get("mb"))
                in_file[0][0 if hit else 1] += 1
                in_file[1][0] += taken
                in_file[1][1] += missed
                item = ET.SubElement(out, "line", number=line.get("nr"), hits="1" if hit else "0", branch="true" if taken + missed else "false")
                if taken + missed:
                    item.set("condition-coverage", f"{100 * taken // (taken + missed)}% ({taken}/{taken + missed})")
            file = ET.SubElement(classes, "class", {"name": f"{name}/{source.get('name')}".replace("/", "."), "filename": path,
                "line-rate": rate(*in_file[0]), "branch-rate": rate(*in_file[1]), "complexity": "0"})
            ET.SubElement(file, "methods")
            file.append(out)
            for total, part in zip((*in_package, all_lines, all_branches), (*in_file, *in_file)):
                total[0] += part[0]
                total[1] += part[1]
            parent = packages[-1]
            parent.set("line-rate", rate(*in_package[0]))
            parent.set("branch-rate", rate(*in_package[1]))
    root = ET.Element("coverage", {"line-rate": rate(*all_lines), "branch-rate": rate(*all_branches),
        "lines-covered": str(all_lines[0]), "lines-valid": str(sum(all_lines)),
        "branches-covered": str(all_branches[0]), "branches-valid": str(sum(all_branches)),
        "complexity": "0", "version": "1", "timestamp": "0"})
    ET.SubElement(ET.SubElement(root, "sources"), "source").text = "."
    root.append(packages)
    return root


if __name__ == "__main__":
    jacoco, folder, target = sys.argv[1:]
    result = convert(ET.parse(jacoco).getroot(), folder.rstrip("/"))
    if result.get("lines-valid") == "0":
        sys.exit("no line of the sources is in the report")
    ET.ElementTree(result).write(target, encoding="utf-8", xml_declaration=True)
    print(f"lines {result.get('lines-covered')} of {result.get('lines-valid')}, branches {result.get('branches-covered')} of {result.get('branches-valid')}")
