var breakBlock = function (x, y, z) {
  var bp = new LS.BP(x, y, z);
  mc.gameMode.startDestroyBlock(bp, LS.Dir.UP);
  for (var i = 0; i < 60; i++) mc.gameMode.continueDestroyBlock(bp, LS.Dir.UP);
  mc.gameMode.stopDestroyBlock();
  return LS.block(x, y, z);
};
print("breakBlock ready");
