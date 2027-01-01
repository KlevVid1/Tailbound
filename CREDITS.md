# Credits и происхождение ассетов

- **Код, дизайн, баланс:** Tailbound (Klevvid), 2027.
- **Модель дракона:** собрана с нуля в Blockbench 5.2.4 через Minecraft-Blockbench-MCP 2.9.0 (рога, морда, хвост, крылья — 48 блоков в 8 группах; рога из 8 сегментов на сторону с загибом). Исходник: `model/dragon.bbmodel`; конвертация: `tools/bbmodel_to_geometry.py` → `src/client/resources/assets/tailbound/geometry/dragon.json`.
- **Текстуры:** процедурные пиксельные паттерны (чешуя, рога, перепонки), генерируются кодом `DragonTextures` и тонируются цветами игрока; базовые grayscale-версии лежат в `src/main/resources/assets/tailbound/textures/entity/dragon/`.
- **Иконка:** нарисована скриптом (пиксель-арт, 64×64).
- **Сторонние ассеты:** не использовались. Готовые модели из каталогов не брали — всё оригинальное.
- **Шрифт/звуки:** ванильные ресурсы Minecraft.

Лицензия проекта: CC0-1.0 (см. `LICENSE`).

- **Разработка:** KlevVid1 совместно с AI-агентом OpenCode (модель DeepSeek V4.1 Flash) под управлением автора.
