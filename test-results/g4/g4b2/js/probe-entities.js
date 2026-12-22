var out = [];
var it = level.entitiesForRendering().iterator();
while (it.hasNext()) {
  var e = it.next();
  out.push(e.getType() + "#" + e.getId());
}
print(out.join(","));
