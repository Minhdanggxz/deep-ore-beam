# Deep Ore Beam (Fabric 1.21.1)

Tia + khối sáng xuyên tường báo **deepslate coal ore** và **deepslate emerald ore**, dò bằng seed
(mô phỏng sinh quặng vanilla như OreSim của Meteor) nên chạy được trên server có anti-xray.

- Phím K: bật/tắt. Chỉ có 1 dòng HUD: số quặng đã đào (than / emerald), lưu trong config.
- Config: `config/deeporebeam.json` (seed mặc định 6608149111735331168).
- Lệnh: `/deeporebeam` (info), `toggle`, `coal`, `emerald`, `seed <số>`, `radius <1-16>`,
  `index coal|emerald <n|-1>`, `reset`.
- Nếu tia không khớp quặng thật: dùng `/deeporebeam index emerald <n>` / `index coal <n>`
  để ép index feature (step UNDERGROUND_ORES), `-1` = tự tính.
- Build: push lên GitHub, Actions sẽ build và up file jar ở mục Artifacts.
