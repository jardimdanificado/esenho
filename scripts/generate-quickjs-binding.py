#!/usr/bin/env python3
"""Generate typed QuickJS wrappers for every EC_API function."""
import re
import sys
from pathlib import Path

header = Path(sys.argv[1]).read_text()
header = re.sub(r"/\*.*?\*/", "", header, flags=re.S)
header = re.sub(r"//[^\n]*", "", header)
header = re.sub(r"^[ \t]*#[^\n]*\n", "", header, flags=re.M)

def split_args(value):
    result, current, depth = [], [], 0
    for char in value:
        if char == "," and depth == 0:
            result.append("".join(current).strip())
            current = []
            continue
        current.append(char)
        if char in "([": depth += 1
        elif char in ")]": depth -= 1
    item = "".join(current).strip()
    if item and item != "void": result.append(item)
    return result

functions = []
pattern = re.compile(r"EC_API\s+([^;]+?)(\s+|\*)(ec_\w+)\s*\((.*?)\)\s*;", re.S)
for match in pattern.finditer(header):
    ret, separator, name, raw_args = match.groups()
    ret = (ret.strip() + (" *" if separator == "*" else "")).strip()
    args = []
    for index, raw in enumerate(split_args(raw_args)):
        raw = re.sub(r"\s+", " ", raw.strip())
        array = re.match(r"(.+?)\s+(\w+)\s*\[[^]]*\]$", raw)
        if array:
            raw = f"{array.group(1)} *{array.group(2)}"
        item = re.search(r"([A-Za-z_]\w*)$", raw)
        if not item:
            raise SystemExit(f"cannot parse argument {raw!r} in {name}")
        args.append((raw[:item.start()].strip(), item.group(1)))
    functions.append((ret.strip(), name, args))

out = ["/* Generated. Do not edit. */", '#include "quickjs.h"', '#include "esenho_core.h"', '#include <stdint.h>', '#include <stddef.h>', '#include <stdlib.h>', "", r'''static int qjs_to_pointer(JSContext *ctx, JSValueConst value, uintptr_t *out) {
    uint64_t number;
    int result;
    if (JS_IsBigInt(ctx, value)) {
        int64_t signed_number;
        result = JS_ToBigInt64(ctx, &signed_number, value);
        number = (uint64_t)signed_number;
    } else result = JS_ToIndex(ctx, &number, value);
    if (result < 0) return -1;
    *out = (uintptr_t)number;
    return 0;
}

static JSValue qjs_return_pointer(JSContext *ctx, const void *value) {
    return JS_NewBigUint64(ctx, (uint64_t)(uintptr_t)value);
}
''']

def is_string(typ):
    return typ.startswith("const char *") and "const *" not in typ
def is_pointer(typ):
    return "*" in typ
def conversion(typ, name, index):
    if is_string(typ):
        return [f"    const char *{name} = JS_ToCString(ctx, argv[{index}]);",
                f"    if (!{name}) return JS_EXCEPTION;"]
    if is_pointer(typ):
        return [f"    uintptr_t {name}_address;",
                f"    if (qjs_to_pointer(ctx, argv[{index}], &{name}_address) < 0) return JS_EXCEPTION;",
                f"    {typ} {name} = ({typ})(uintptr_t){name}_address;"]
    if "float" in typ or "double" in typ:
        return [f"    double {name}_number;",
                f"    if (JS_ToFloat64(ctx, &{name}_number, argv[{index}]) < 0) return JS_EXCEPTION;",
                f"    {typ} {name} = ({typ}){name}_number;"]
    return [f"    int64_t {name}_number;",
            f"    if (JS_ToInt64(ctx, &{name}_number, argv[{index}]) < 0) return JS_EXCEPTION;",
            f"    {typ} {name} = ({typ}){name}_number;"]

for ret, name, args in functions:
    out += [f"static JSValue qjs_{name}(JSContext *ctx, JSValueConst this_val, int argc, JSValueConst *argv) {{",
            f"    (void)this_val;", f"    if (argc != {len(args)}) return JS_ThrowTypeError(ctx, \"{name}: expected {len(args)} arguments\");"]
    for i, (typ, arg) in enumerate(args): out += conversion(typ, arg, i)
    call = f"{name}(" + ", ".join(arg for _, arg in args) + ")"
    if ret == "void":
        out += [f"    {call};", "    " + "\n    ".join(f"JS_FreeCString(ctx, {arg});" for typ, arg in args if is_string(typ)), "    return JS_UNDEFINED;"]
    elif ret.startswith("const char *") or ret == "char *":
        out += [f"    {ret} result = {call};", "    " + "\n    ".join(f"JS_FreeCString(ctx, {arg});" for typ, arg in args if is_string(typ)), "    return result ? JS_NewString(ctx, result) : JS_NULL;"]
    elif is_pointer(ret):
        out += [f"    {ret} result = {call};", "    " + "\n    ".join(f"JS_FreeCString(ctx, {arg});" for typ, arg in args if is_string(typ)), "    return qjs_return_pointer(ctx, result);"]
    else:
        out += [f"    {ret} result = {call};", "    " + "\n    ".join(f"JS_FreeCString(ctx, {arg});" for typ, arg in args if is_string(typ))]
        if "float" in ret or "double" in ret: out.append("    return JS_NewFloat64(ctx, (double)result);")
        elif ret == "uint64_t": out.append("    return JS_NewBigUint64(ctx, result);")
        else: out.append("    return JS_NewInt64(ctx, (int64_t)result);")
    out.append("}")

out += ["", "EC_API void ec_qjs_install(JSContext *ctx) {", "    JSValue global = JS_GetGlobalObject(ctx);", "    JSValue esenho = JS_NewObject(ctx);", "    JSValue core = JS_NewObject(ctx);"]
for _, name, args in functions:
    out.append(f'    JS_SetPropertyStr(ctx, core, "{name}", JS_NewCFunction(ctx, qjs_{name}, "{name}", {len(args)}));')
out += ["    JS_SetPropertyStr(ctx, esenho, \"core\", core);", "    JS_SetPropertyStr(ctx, global, \"esenho\", esenho);", "    JS_FreeValue(ctx, global);", "}", ""]
Path(sys.argv[2]).write_text("\n".join(out))
