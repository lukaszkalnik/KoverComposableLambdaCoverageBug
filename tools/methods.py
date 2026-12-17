"""Lists every method of the repro's classes in a Kover/JaCoCo XML report with its line counters."""
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
n = 0
for cls in root.iter("class"):
    name = cls.get("name")
    if not name.startswith("repro/"):
        continue
    for m in cls.iter("method"):
        line = {c.get("type"): (c.get("missed"), c.get("covered")) for c in m.iter("counter")}.get("LINE", ("-", "-"))
        print(f"{name.split('/')[-1]}.{m.get('name')}{m.get('desc')} line={m.get('line')} LINE missed={line[0]} covered={line[1]}")
        n += 1
print(f"# {n} methods")
