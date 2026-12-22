var out = [];
for (var i = 0; i < level.players().size(); i++) {
  var p = level.players().get(i);
  out.push(p.getScoreboardName() + " glowing=" + p.isCurrentlyGlowing() + " invisible=" + p.isInvisible());
}
print(out.join(" | "));
