#!/usr/bin/env python3
#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#
"""Check the licenses in CycloneDX SBOMs against the license policy and write a Markdown report.

The policy is the JSON form of `.github/dependency-review-config.yml`; its keys `allow-licenses` and
`allow-dependencies-licenses` are used. Usage:

    license-report.py --policy policy.json --sbom "Backend (Gradle)=bom.json" --sbom "Frontend (npm)=bom.json" \
        --output license-report.md --summary-output summary.md [--fail-on-violations]
"""

import argparse
import json
import re
import sys
from dataclasses import dataclass
from urllib.parse import unquote

ALLOWED = "allowed"
EXCEPTED = "accepted exception"
NOT_ALLOWED = "not allowed"
UNKNOWN = "unknown"
STATUS_ORDER = [NOT_ALLOWED, UNKNOWN, EXCEPTED, ALLOWED]
STATUS_ICONS = {NOT_ALLOWED: "❌", UNKNOWN: "❓", EXCEPTED: "☑️", ALLOWED: "✅"}


@dataclass
class Dependency:
    name: str
    version: str
    purl: str
    license: str
    status: str


class LicenseExpressionError(ValueError):
    pass


def tokenize(expression):
    return re.findall(r"\(|\)|[^\s()]+", expression)


def is_expression_allowed(expression, allowed_licenses):
    """Evaluate an SPDX license expression: OR needs one allowed side, AND needs both."""
    tokens = tokenize(expression)
    position = 0

    def peek():
        return tokens[position] if position < len(tokens) else None

    def take():
        nonlocal position
        token = peek()
        if token is None:
            raise LicenseExpressionError(f"unexpected end of '{expression}'")
        position += 1
        return token

    def parse_or():
        result = parse_and()
        while peek() is not None and peek().upper() == "OR":
            take()
            right = parse_and()
            result = result or right
        return result

    def parse_and():
        result = parse_license()
        while peek() is not None and peek().upper() == "AND":
            take()
            right = parse_license()
            result = result and right
        return result

    def parse_license():
        token = take()
        if token == "(":
            result = parse_or()
            if take() != ")":
                raise LicenseExpressionError(f"missing ')' in '{expression}'")
            return result
        if token == ")" or token.upper() in ("AND", "OR", "WITH"):
            raise LicenseExpressionError(f"unexpected '{token}' in '{expression}'")
        # 'X+' means version X or any later version, so either form on the allowlist allows it
        license_ids = [token[:-1], f"{token[:-1]}-or-later"] if token.endswith("+") else [token]
        if peek() is not None and peek().upper() == "WITH":
            take()
            exception = take()
            license_ids = [f"{license_id} WITH {exception}" for license_id in license_ids]
        return any(license_id.lower() in allowed_licenses for license_id in license_ids)

    result = parse_or()
    if peek() is not None:
        raise LicenseExpressionError(f"unexpected '{peek()}' in '{expression}'")
    return result


def license_texts(component):
    """Return the SPDX expressions of a component, or license names that are no SPDX identifier."""
    expressions, names = [], []
    for entry in component.get("licenses", []):
        if "expression" in entry:
            expressions.append(entry["expression"])
        elif "license" in entry:
            license_entry = entry["license"]
            if "id" in license_entry:
                expressions.append(license_entry["id"])
            elif "name" in license_entry:
                names.append(license_entry["name"])
    return expressions, names


def normalize_purl(purl, keep_version):
    purl = unquote(purl.split("?")[0].split("#")[0])
    if not keep_version:
        # the version is after the last '@' that follows the last '/'
        name_start = purl.rfind("/")
        version_start = purl.find("@", name_start)
        if version_start != -1:
            purl = purl[:version_start]
    return purl


def is_excepted(purl, exceptions):
    if not purl:
        return False
    return normalize_purl(purl, True) in exceptions or normalize_purl(purl, False) in exceptions


def classify(component, allowed_licenses, exceptions):
    expressions, names = license_texts(component)
    # several licenses on one component, such as several <license> elements in a POM, are a choice
    license_text = " OR ".join(f"({expression})" if " " in expression else expression for expression in expressions)
    shown_license = " OR ".join(expressions + [f'"{name}"' for name in names]) or "(none)"
    purl = component.get("purl", "")
    if is_excepted(purl, exceptions):
        status = EXCEPTED
    elif expressions:
        try:
            allowed = is_expression_allowed(license_text, allowed_licenses)
        except LicenseExpressionError:
            allowed = False
        if allowed or names and any(name.lower() in allowed_licenses for name in names):
            status = ALLOWED
        else:
            status = UNKNOWN if names else NOT_ALLOWED
    elif names:
        status = ALLOWED if any(name.lower() in allowed_licenses for name in names) else UNKNOWN
    else:
        status = UNKNOWN
    name = component.get("name", "")
    if component.get("group"):
        name = f"{component['group']}:{name}" if purl.startswith("pkg:maven/") else f"{component['group']}/{name}"
    return Dependency(name, component.get("version", ""), purl, shown_license, status)


def all_components(components):
    for component in components:
        yield component
        yield from all_components(component.get("components", []))


def read_dependencies(sbom_path, allowed_licenses, exceptions):
    with open(sbom_path, encoding="utf-8") as sbom_file:
        sbom = json.load(sbom_file)
    dependencies = {}
    for component in all_components(sbom.get("components", [])):
        if component.get("type") not in (None, "library", "framework"):
            continue
        dependency = classify(component, allowed_licenses, exceptions)
        dependencies[dependency.purl or f"{dependency.name}@{dependency.version}"] = dependency
    return sorted(dependencies.values(), key=lambda dependency: (dependency.name.lower(), dependency.version))


def escape(text):
    return text.replace("|", "\\|").replace("\n", " ")


def dependency_table(dependencies):
    lines = ["| Status | Dependency | Version | License |", "|---|---|---|---|"]
    for dependency in dependencies:
        lines.append(
            f"| {STATUS_ICONS[dependency.status]} {dependency.status} | {escape(dependency.name)} "
            f"| {escape(dependency.version)} | {escape(dependency.license)} |"
        )
    return lines


def build_reports(results):
    summary = [
        "## License report",
        "",
        "Dependencies that ZAC ships, checked against `.github/dependency-review-config.yml`.",
        "",
        "| SBOM | Dependencies | " + " | ".join(f"{STATUS_ICONS[status]} {status}" for status in STATUS_ORDER) + " |",
        "|---|---|" + "---|" * len(STATUS_ORDER),
    ]
    for title, dependencies in results:
        counts = [sum(1 for dependency in dependencies if dependency.status == status) for status in STATUS_ORDER]
        summary.append(f"| {title} | {len(dependencies)} | " + " | ".join(str(count) for count in counts) + " |")
    attention = [
        (title, [dependency for dependency in dependencies if dependency.status in (NOT_ALLOWED, UNKNOWN)])
        for title, dependencies in results
    ]
    summary += ["", "### Needs review", ""]
    if all(not dependencies for _, dependencies in attention):
        summary.append("Every dependency has an allowed license or an accepted exception.")
    for title, dependencies in attention:
        if dependencies:
            summary += [f"#### {title}", ""] + dependency_table(dependencies) + [""]
    summary += [
        "",
        "Review a dependency that needs review: replace it, or accept it by adding its purl with the reason to",
        "`allow-dependencies-licenses`. A license name in quotes is no SPDX identifier; check the license by hand.",
    ]
    full = summary + ["", "### All dependencies", ""]
    for title, dependencies in results:
        full += [f"#### {title}", ""] + dependency_table(dependencies) + [""]
    return "\n".join(summary) + "\n", "\n".join(full) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--policy", required=True, help="JSON form of .github/dependency-review-config.yml")
    parser.add_argument("--sbom", action="append", required=True, metavar="TITLE=PATH", help="CycloneDX JSON SBOM")
    parser.add_argument("--output", required=True, help="Markdown report with all dependencies")
    parser.add_argument("--summary-output", help="Markdown report with only the summary and what needs review")
    parser.add_argument("--fail-on-violations", action="store_true", help="exit with 1 when a dependency needs review")
    arguments = parser.parse_args()

    with open(arguments.policy, encoding="utf-8") as policy_file:
        policy = json.load(policy_file)
    allowed_licenses = {license_id.lower() for license_id in policy.get("allow-licenses") or []}
    exceptions = {normalize_purl(purl, True) for purl in policy.get("allow-dependencies-licenses") or []}

    results = []
    for sbom_argument in arguments.sbom:
        title, separator, path = sbom_argument.partition("=")
        if not separator:
            parser.error(f"--sbom needs TITLE=PATH, not '{sbom_argument}'")
        results.append((title, read_dependencies(path, allowed_licenses, exceptions)))

    summary, full = build_reports(results)
    with open(arguments.output, "w", encoding="utf-8") as output_file:
        output_file.write(full)
    if arguments.summary_output:
        with open(arguments.summary_output, "w", encoding="utf-8") as summary_file:
            summary_file.write(summary)

    needs_review = sum(
        1 for _, dependencies in results for dependency in dependencies if dependency.status in (NOT_ALLOWED, UNKNOWN)
    )
    print(f"{needs_review} dependencies need review")
    return 1 if arguments.fail_on_violations and needs_review else 0


if __name__ == "__main__":
    sys.exit(main())
