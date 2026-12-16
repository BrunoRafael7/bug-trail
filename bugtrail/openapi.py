"""Read the operations of an OpenAPI 3 document."""

from typing import Any

from pydantic import BaseModel

METHODS = ("get", "post", "put", "patch", "delete")


class Operation(BaseModel):
    id: str
    method: str
    path: str
    statuses: list[str]
    path_parameters: dict[str, dict]
    body_schema: dict | None


def resolve(document: dict, node: Any) -> Any:
    """Follow local ``$ref`` links, such as ``#/components/schemas/Book``."""
    for _ in range(20):  # a chain longer than this is a loop
        if not isinstance(node, dict) or "$ref" not in node:
            return node
        target: Any = document
        for part in str(node["$ref"]).removeprefix("#/").split("/"):
            part = part.replace("~1", "/").replace("~0", "~")
            target = target.get(part) if isinstance(target, dict) else None
        node = target
    return {}


def read_operations(document: dict) -> list[Operation]:
    """Return the operations, or raise ValueError with a message for the user."""
    if not str(document.get("openapi", "")).startswith("3"):
        raise ValueError("This isn't an OpenAPI 3 file. Export the API description as OpenAPI 3 JSON.")
    if not isinstance(document.get("paths"), dict):
        raise ValueError("This OpenAPI file has no paths.")
    operations = []
    for path, item in document["paths"].items():
        item = resolve(document, item)
        if not isinstance(item, dict):
            continue
        for method in METHODS:
            details = item.get(method)
            if not isinstance(details, dict):
                continue
            parameters = [
                resolve(document, p) or {}
                for p in [*item.get("parameters", []), *details.get("parameters", [])]
            ]
            body = resolve(document, details.get("requestBody")) or {}
            schema = body.get("content", {}).get("application/json", {}).get("schema")
            operations.append(Operation(
                id=f"{method.upper()} {path}",
                method=method.upper(),
                path=path,
                statuses=sorted(map(str, details.get("responses", {}))),
                path_parameters={
                    p["name"]: resolve(document, p.get("schema")) or {}
                    for p in parameters
                    if p.get("in") == "path" and "name" in p
                },
                body_schema=resolve(document, schema),
            ))
    if not operations:
        raise ValueError("This OpenAPI file has no operations.")
    return operations


def simple_value(document: dict, schema: Any, depth: int = 0) -> Any:
    """One plain value that fits a schema. It doesn't try limits or partitions."""
    schema = resolve(document, schema) or {}
    if depth > 8:
        return None
    for key in ("default", "example", "const"):
        if key in schema:
            return schema[key]
    if schema.get("enum"):
        return schema["enum"][0]
    for key in ("anyOf", "oneOf", "allOf"):
        if schema.get(key):
            return simple_value(document, schema[key][0], depth + 1)
    kind = schema.get("type")
    if isinstance(kind, list):
        kind = kind[0]
    if kind == "object" or "properties" in schema:
        return {
            name: simple_value(document, child, depth + 1)
            for name, child in schema.get("properties", {}).items()
        }
    if kind == "array":
        return [simple_value(document, schema.get("items"), depth + 1)]
    if kind in ("integer", "number"):
        return schema.get("minimum", 1)
    if kind == "boolean":
        return True
    formats = {"date": "2030-01-01", "date-time": "2030-01-01T00:00:00Z"}
    return formats.get(schema.get("format"), "example")
