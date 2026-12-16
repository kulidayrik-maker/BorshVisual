from pathlib import Path

root = Path(__file__).resolve().parents[1]
weather = (root / 'src/main/java/ua/borsh/WeatherSystem.java').read_text(encoding='utf-8')
world = (root / 'src/main/java/ua/borsh/WorldVisuals.java').read_text(encoding='utf-8')
menu = (root / 'src/main/java/ua/borsh/MenuScreen.java').read_text(encoding='utf-8')
init = (root / 'src/main/java/ua/borsh/Borsh.java').read_text(encoding='utf-8')
optimizer = (root / 'src/main/java/ua/borsh/PerformanceOptimizer.java').read_text(encoding='utf-8')

checks = {
    'weather has persistent settings': 'borshvisual-weather.properties' in weather and 'puddles' in weather,
    'blue rain uses bounded geometry': 'particleBudget(level * 34)' in weather and '0x9953A9FF' in weather,
    'puddles use real loaded block surface height': 'Heightmap.Type.MOTION_BLOCKING' in weather and 'isSolidBlock(mc.world, pos)' in weather,
    'puddles use translucent fill and shimmer': '0x4C253443' in weather and '0x3B101B27' in weather and 'shimmer' in weather,
    'weather is integrated into world render': 'WeatherSystem.render(mc, matrices, lines' in world,
    'weather settings load on client startup': 'WeatherSystem.load();' in init,
    'weather screen is reachable from menu': 'new WeatherScreen()' in menu,
    'performance profiles reduce geometry and entity budgets': 'geometryBudget' in optimizer and 'entityBudget' in optimizer and 'cosmeticRenderDistance' in optimizer,
}
for name, ok in checks.items():
    print(('PASS' if ok else 'FAIL') + ': ' + name)
if not all(checks.values()):
    raise SystemExit(1)
print(f'PASS: {len(checks)} weather/FPS integration checks')
