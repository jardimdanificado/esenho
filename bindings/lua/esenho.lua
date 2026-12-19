local ffi = require("ffi")
local source = debug.getinfo(1, "S").source:sub(2)
local directory = source:match("^(.*)/") or "."
local header_path = directory .. "/../../src/include/esenho_core.h"

local header_file = assert(io.open(header_path, "rb"))
local header = header_file:read("*a")
header_file:close()

local constants = {}
for name, value in header:gmatch("#define%s+(EC_[A-Z0-9_]+)%s+(%d+)") do
    constants[name] = tonumber(value)
    header = header:gsub("%f[%w_]" .. name .. "%f[^%w_]", value)
end

header = header:gsub("/%*.-%*/", "")
header = header:gsub("//[^\n]*", "")
header = header:gsub("#[^\n]*\n", "")
header = header:gsub('extern%s+"C"%s*{', "")
header = header:gsub("\n}%s*$", "")
header = header:gsub("EC_API%s+", "")
ffi.cdef(header)

local library_path = os.getenv("ESENHO_CORE_LIB") or "libesenho_wagnostic.so"
local core = ffi.load(library_path)
local binding = { ffi = ffi, C = core, constants = constants }

return setmetatable(binding, {
    __index = function(_, name)
        if name:match("^ec_") then return core[name] end
    end,
})
