"""Prints how many tests ran and which took longest, from the reports that Gradle leaves behind."""
import glob
import xml.etree.ElementTree as xml

times, skipped = [], 0
for report in glob.glob("*/build/test-results/**/*.xml", recursive=True):
    for test in xml.parse(report).iter("testcase"):
        if test.find("skipped") is not None:
            skipped += 1
        times.append((float(test.get("time", 0)), f"{test.get('classname', '').split('.')[-1]}.{test.get('name')}"))
print(f"{len(times)} tests, {skipped} of them skipped, {sum(t for t, _ in times):.0f} seconds in all. The slowest:")
for seconds, name in sorted(times, reverse=True)[:25]:
    print(f"{seconds:7.1f} s  {name}")
