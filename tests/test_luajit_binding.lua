package.path = "bindings/lua/?.lua;" .. package.path
local esenho = require("esenho")
assert(esenho.constants.EC_MAX_CURVE_POINTS == 32)
assert(type(esenho.ec_init) == "cdata")
assert(type(esenho.ec_wasm_brush_has_backend) == "cdata")
print("LuaJIT binding ABI loaded")
