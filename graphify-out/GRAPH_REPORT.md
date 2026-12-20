# Graph Report - open_health  (2026-12-03)

## Corpus Check
- Large corpus: 303 files · ~547,620 words. Semantic extraction will be expensive (many Claude tokens). Consider running on a subfolder.

## Summary
- 10826 nodes · 26007 edges · 260 communities (212 shown, 48 thin omitted)
- Extraction: 96% EXTRACTED · 4% INFERRED · 0% AMBIGUOUS · INFERRED: 1083 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Community Hubs (Navigation)
- vendored torch-sys C++ API (torch_api_generated.cpp A)
- vendored torch-sys Rust bindings (c_generated.rs A)
- vendored torch-sys Rust bindings (c_generated.rs B)
- vendored torch-sys Rust bindings (c_generated.rs C)
- vendored torch-sys C++ API (torch_api_generated.cpp B)
- dashboard server (oura-cli dashboard + API)
- sleep-score fitting and daily-build tools
- oura-summary daily summary builder
- iOS Reports views + day-report screenshots
- oura-models incremental inference
- vendored torch-sys torch_api.cpp core
- activity-model runner and epoch-time tools
- iOS Models.swift view models
- iOS OuraApp app shell and FFI bridge
- vendored torch_api.cpp and stb_image
- oura-models activity model
- oura-models CVA model and tests
- vendored torch-sys C++ API (torch_api_generated.cpp C)
- vendored stb_image
- vendored torch-sys lib.rs bindings
- vendored stb_image_write
- iOS ring sync and BLE transport
- module: crates/oura-models/src/stress.rs
- module: dashboard/README.md
- module: apps/ios/OuraApp/Components.swift
- module: tools/run_sleep_model.py
- module: tools/nssa_extract/lift.py
- module: apps/ios/OuraApp/Reports.swift
- module: apps/ios/OuraApp/Theme.swift
- module: tools/ibi_correction.py
- module: apps/ios/OuraApp/Tests/StabilityTests.swift
- module: apps/ios/OuraApp/project-ci.yml
- module: vendor/torch-sys/libtch/stb_image.h
- module: apps/ios/OuraApp/BLETransport.swift
- module: crates/oura-cli/src/main.rs
- module: crates/oura-models/tests/stress_test.rs
- module: apps/ios/OuraApp/HealthExport.swift
- module: apps/ios/OuraApp/ModelCache.swift
- module: crates/oura-summary/src/hourly_hr.rs
- module: tools/event_cache.py
- module: crates/nssa-plumbing/src/breath.rs
- module: apps/ios/OuraApp/RawData.swift
- module: tools/nssa_ops.py
- module: dashboard/web/blood.js
- module: dashboard/web/dna.js
- module: apps/ios/generated/oura_core.swift
- module: tools/oura_protocol.py
- module: crates/nssa-plumbing/src/cache.rs
- module: vendor/oura-store/src/storage.rs
- module: crates/oura-models/tests/activity_incremental_test.rs
- module: vendor/oura-store/src/storage.rs
- module: tools/nssa_inputs.py
- module: apps/ios/OuraApp/IbiCorrection.swift
- module: crates/ibi-correct/src/lib.rs
- module: vendor/torch-sys/build.rs
- module: crates/oura-models/tests/activity_test.rs
- module: dashboard/web/app.js
- module: tools/nssa_classifier.py
- module: apps/ios/generated/oura_core.swift
- module: crates/oura-models/src/illness.rs
- module: apps/ios/GOAL.md
- module: apps/ios/OuraApp/ModelProgress.swift
- module: apps/ios/OuraApp/Diagnostics.swift
- module: apps/ios/OuraApp/Models.swift
- module: apps/ios/OuraApp/EventStore.swift
- module: apps/ios/OuraApp/SleepStaging.swift
- module: crates/oura-cli/src/dna.rs
- module: crates/oura-models/tests/illness_test.rs
- module: crates/oura-cli/src/activity_model.rs
- module: apps/ios/OuraApp/HeartRate.swift
- module: crates/oura-summary/src/research_export.rs
- module: tools/run_illness_model.py
- module: crates/nssa-plumbing/src/clock.rs
- module: apps/ios/generated/oura_core.swift
- module: crates/oura-cli/src/blood.rs
- module: crates/oura-dna/src/vcf.rs
- module: crates/oura-summary/src/ring_time.rs
- module: tools/test_mobile_activity.py
- module: vendor/torch-sys/libtch/stb_image.h
- module: vendor/torch-sys/libtch/stb_image_resize.h
- module: tools/android_oura_key_extract.py
- module: tools/nssa_plumbing_golden.py
- module: crates/nssa-plumbing/tests/golden.rs
- module: crates/oura-summary/src/lib.rs
- module: crates/oura-dna/src/score.rs
- module: crates/nssa-plumbing/src/grid.rs
- module: crates/nssa-plumbing/src/inputs.rs
- module: crates/oura-core/src/lib.rs
- module: vendor/torch-sys/libtch/stb_image.h
- module: vendor/torch-sys/src/lib.rs
- module: apps/ios/OuraApp/IllnessModel.swift
- module: vendor/torch-sys/src/lib.rs
- module: vendor/torch-sys/src/lib.rs
- module: apps/ios/OuraApp/ActivityModel.swift
- module: vendor/torch-sys/libtch/stb_image.h
- module: crates/oura-cli/src/main.rs
- module: dashboard/web/app.js
- module: apps/ios/generated/oura_core.swift
- module: apps/ios/OuraApp/DayExport.swift
- module: crates/oura-cli/src/blood.rs
- module: apps/ios/OuraApp/WorkCoordinator.swift
- module: dashboard/web/app.js
- module: tools/nssa_extract/export.py
- module: apps/ios/generated/oura_core.swift
- module: crates/oura-dna/src/pgs.rs
- module: docs/algorithms/daily-summaries-and-baselines.md
- module: apps/ios/generated/oura_core.swift
- module: apps/ios/generated/oura_core.swift
- module: apps/ios/OuraApp/Models.swift
- module: apps/ios/OuraApp/project.yml
- module: crates/oura-core/src/lib.rs
- module: crates/oura-models/src/activity.rs
- module: crates/oura-summary/src/sleep_score.rs
- module: vendor/torch-sys/libtch/stb_image_resize.h
- module: crates/nssa-plumbing/examples/plumbing_bench.rs
- module: crates/oura-dna/src/lib.rs
- module: crates/oura-models/src/illness.rs
- module: tools/test_sleep_charts.cjs
- module: crates/oura-cli/src/motion_server.rs
- module: apps/ios/OuraApp/ProfileSettings.swift
- module: apps/ios/OuraApp/RingSync.swift
- module: crates/oura-models/src/illness.rs
- module: docs/screenshots/symptom-radar-dark.png
- module: vendor/torch-sys/src/traits.rs
- module: vendor/torch-sys/libtch/stb_image.h
- module: vendor/torch-sys/src/io.rs
- module: tools/test_day_view.cjs
- module: vendor/torch-sys/libtch/stb_image.h
- module: vendor/torch-sys/libtch/stb_image_resize.h
- module: crates/oura-models/src/activity.rs
- module: crates/oura-models/src/illness.rs
- module: vendor/torch-sys/libtch/stb_image_resize.h
- module: vendor/torch-sys/libtch/torch_api.cpp
- module: docs/screenshots/overview.png
- module: dashboard/web/ring.js
- module: crates/oura-cli/src/blood.rs
- module: crates/oura-summary/src/symptoms.rs
- module: dashboard/web/app.js
- module: docs/clients-web-and-ios.md
- module: .github/workflows/ios-validation.yml
- module: vendor/torch-sys/libtch/torch_api_generated.cpp
- module: vendor/torch-sys/src/lib.rs
- module: docs/algorithms/sleep-staging.md
- module: crates/oura-cli/src/blood.rs
- module: crates/oura-models/src/activity.rs
- module: apps/ios/OuraApp/Tests/StabilityTests.swift
- module: crates/oura-core/src/lib.rs
- module: crates/oura-core/src/lib.rs
- module: docs/screenshots/symptom-radar-collapsed-dark.png
- module: apps/ios/generated/oura_core.swift
- module: apps/ios/OuraApp/ResearchExport.swift
- module: crates/oura-cli/src/blood.rs
- module: crates/oura-dna/src/catalog.rs
- module: crates/oura-models/src/stress.rs
- module: crates/oura-models/tests/stress_test.rs
- module: docs/cva-cardiovascular-age.md
- module: crates/oura-summary/src/research_export.rs
- module: crates/oura-summary/src/ring_time.rs
- module: dashboard/web/logs.js
- module: docs/algorithms/illness-detection.md
- module: vendor/torch-sys/libtch/torch_python.cpp
- module: tools/run_models.py
- module: apps/ios/OuraApp/Core.swift
- module: apps/ios/OuraApp/Models.swift
- module: apps/ios/OuraApp/Models.swift
- module: crates/ibi-correct/tests/golden.rs
- module: docs/python-to-rust-plan.md
- module: crates/oura-models/src/illness.rs
- module: crates/oura-summary/src/ring_time.rs
- module: docs/screenshots/symptom-radar-light.png
- module: vendor/torch-sys/src/cuda.rs
- module: crates/oura-cli/src/pyrunner.rs
- module: .github/workflows/ios-validation.yml
- module: CLAUDE.md
- module: apps/ios/OuraApp/BLETransport.swift
- module: docs/incremental-recompute.md
- module: apps/ios/OuraApp/NssaOps.c
- module: crates/oura-cli/src/blood.rs
- module: crates/oura-cli/src/game.rs
- module: crates/oura-cli/src/main.rs
- module: crates/oura-models/src/illness.rs
- module: docs/ios/stability-validation.md
- module: apps/ios/OuraApp/project.yml
- module: dashboard/web/app.js
- module: dashboard/web/app.js
- module: dashboard/web/profile.js
- module: docs/screenshots/symptom-radar-expanded-dark.png
- module: vendor/torch-sys/libtch/torch_api.cpp
- module: apps/ios/OuraApp/project.yml
- module: crates/oura-summary/src/lib.rs
- module: crates/oura-summary/src/lib.rs
- module: crates/oura-summary/src/ring_time.rs
- module: docs/screenshots/pairing-help-light.png
- module: docs/screenshots/pairing-sync-dark.png
- module: crates/ibi-correct/Cargo.toml
- module: apps/ios/OuraApp/Reports.swift
- module: docs/spo2-calibration.md
- module: crates/oura-core/src/lib.rs
- module: crates/oura-models/src/incremental.rs
- module: crates/oura-models/src/stress.rs
- module: docs/profiles.md
- module: vendor/oura-store/src/error.rs
- module: vendor/torch-sys/libtch/torch_api.cpp
- module: apps/ios/OuraApp/Assets.xcassets/AppIcon.appiconset/icon-1024.png
- module: apps/ios/OuraApp/project.yml
- module: apps/ios/OuraApp/project.yml
- module: crates/oura-models/src/illness.rs
- module: tools/extract_oura_realm_key.js
- module: apps/ios/OuraApp/project.yml
- module: apps/ios/OuraApp/project.yml
- module: apps/ios/OuraApp/RingSync.swift
- module: dashboard/web/app.js
- module: vendor/torch-sys/src/python.rs
- module: apps/ios/generated/oura_core.swift
- module: apps/ios/generated/oura_core.swift
- module: crates/oura-dna/src/lib.rs
- module: dashboard/web/app.js
- module: .github/workflows/ios-validation.yml
- module: apps/ios/spike/build_libtorch_ios.sh
- module: crates/oura-ffi/src/lib.rs
- module: apps/ios/OuraApp/build_run.sh
- module: apps/ios/OuraApp/build_run_torch.sh
- module: ci_scripts/ci_post_clone.sh
- module: dashboard/web/icons/act-cycling.svg
- module: dashboard/web/icons/act-default.svg
- module: dashboard/web/icons/act-kcal.svg
- module: dashboard/web/icons/act-running.svg
- module: dashboard/web/icons/act-strength.svg
- module: dashboard/web/icons/act-swimming.svg
- module: dashboard/web/icons/act-walking.svg
- module: dashboard/web/icons/act-yoga.svg
- module: dashboard/web/icons/arrow-left.svg
- module: dashboard/web/icons/arrows-clockwise.svg
- module: dashboard/web/icons/battery-high.svg
- module: dashboard/web/icons/cpu.svg
- module: dashboard/web/icons/dna.svg
- module: dashboard/web/icons/drop.svg
- module: dashboard/web/icons/flask.svg
- module: dashboard/web/icons/heartbeat.svg
- module: dashboard/web/icons/magnifying-glass.svg
- module: dashboard/web/icons/moon.svg
- module: dashboard/web/icons/person-simple-run.svg
- module: dashboard/web/icons/ring.svg
- module: dashboard/web/icons/terminal.svg
- module: dashboard/web/icons/test-tube.svg
- module: dashboard/web/icons/upload-simple.svg
- module: dashboard/web/icons/user.svg
- module: dashboard/web/icons/warning.svg
- module: dashboard/web/icons/wind.svg
- module: crates/oura-ffi/Cargo.toml
- module: vendor/torch-sys/Cargo.toml

## God Nodes (most connected - your core abstractions)
1. `C_tensor` - 2707 edges
2. `tensor` - 2587 edges
3. `C_scalar` - 329 edges
4. `scalar` - 325 edges
5. `device_of_int()` - 90 edges
6. `of_carray_tensor()` - 65 edges
7. `NightRow` - 62 edges
8. `Store` - 58 edges
9. `Obs` - 44 edges
10. `build_summary()` - 43 edges

## Surprising Connections (you probably didn't know these)
- `Symptom Radar (on-device overnight-biometrics illness-signs assessment)` --semantically_similar_to--> `.symptomRadar`  [AMBIGUOUS] [semantically similar]
  docs/screenshots/symptom-radar-dark.png → apps/ios/OuraApp/Models.swift
- `Overnight measurements list (4 label/value rows, expanded by default)` --semantically_similar_to--> `BiomarkerRow`  [AMBIGUOUS] [semantically similar]
  docs/screenshots/symptom-radar-dark.png → apps/ios/OuraApp/Reports.swift
- `Unified 'today' card on the home screen: one bordered card containing the SLEEP region above a hairline separator and the ACTIVITY region below, each region separately tappable to its own report` --semantically_similar_to--> `dayCard()`  [INFERRED] [semantically similar]
  docs/screenshots/overview.png → dashboard/web/app.js
- `"sessions" section: detected workout/activity session rows, or the empty-day line when none were detected` --conceptually_related_to--> `SessionRow`  [AMBIGUOUS]
  docs/screenshots/activity.png → apps/ios/OuraApp/Components.swift
- `'overnight signals' model-free fallback (signal lanes only, no hypnogram, analysis unavailable for the night)` --implements--> `Polysomnograph`  [AMBIGUOUS]
  docs/screenshots/sleep.png → apps/ios/OuraApp/Reports.swift

## Import Cycles
- 1-file cycle: `vendor/oura-store/src/error.rs -> vendor/oura-store/src/error.rs`
- 2-file cycle: `crates/nssa-plumbing/src/clock.rs -> crates/nssa-plumbing/src/lib.rs -> crates/nssa-plumbing/src/clock.rs`
- 2-file cycle: `crates/nssa-plumbing/src/grid.rs -> crates/nssa-plumbing/src/lib.rs -> crates/nssa-plumbing/src/grid.rs`
- 2-file cycle: `crates/oura-dna/src/lib.rs -> crates/oura-dna/src/pgs.rs -> crates/oura-dna/src/lib.rs`
- 2-file cycle: `crates/oura-dna/src/lib.rs -> crates/oura-dna/src/score.rs -> crates/oura-dna/src/lib.rs`
- 2-file cycle: `vendor/oura-store/src/lib.rs -> vendor/oura-store/src/storage.rs -> vendor/oura-store/src/lib.rs`
- 3-file cycle: `crates/nssa-plumbing/src/clock.rs -> crates/nssa-plumbing/src/lib.rs -> crates/nssa-plumbing/src/grid.rs -> crates/nssa-plumbing/src/clock.rs`
- 3-file cycle: `crates/nssa-plumbing/src/grid.rs -> crates/nssa-plumbing/src/num.rs -> crates/nssa-plumbing/src/lib.rs -> crates/nssa-plumbing/src/grid.rs`
- 3-file cycle: `crates/oura-dna/src/lib.rs -> crates/oura-dna/src/pgs.rs -> crates/oura-dna/src/score.rs -> crates/oura-dna/src/lib.rs`
- 3-file cycle: `crates/oura-dna/src/catalog.rs -> crates/oura-dna/src/score.rs -> crates/oura-dna/src/lib.rs -> crates/oura-dna/src/catalog.rs`
- 4-file cycle: `crates/nssa-plumbing/src/bedtimes.rs -> crates/nssa-plumbing/src/clock.rs -> crates/nssa-plumbing/src/lib.rs -> crates/nssa-plumbing/src/grid.rs -> crates/nssa-plumbing/src/bedtimes.rs`

## Hyperedges (group relationships)
- **Dashboard subnav tab set (Overview / DNA / Blood / Ring health / Logs)** — dashboard_web_index, dashboard_web_dna, dashboard_web_blood, dashboard_web_ring, dashboard_web_logs [EXTRACTED 1.00]
- **build_summary() is the single shared contract behind both clients** — claude_oura_summary_build_summary, claude_web_dashboard_client, claude_ios_client_app, apps_ios_goal, dashboard_web_index, apps_ios_goal_modelrunner_trait [INFERRED 0.95]
- **Local-first guarantee: analysis and storage never leave the machine** — readme_data_ownership_pledge, dashboard_readme_local_only_computation, apps_ios_goal_local_only_on_device, dashboard_web_dna_genome_privacy, dashboard_web_blood_blood_db_local_store, dashboard_web_index [INFERRED 0.95]
- **Two clients, one shared summary brain** — docs_clients_web_and_ios_dual_client_sync_rule, docs_clients_web_and_ios_oura_summary_shared_brain, dashboard_web_app_js, apps_ios_ouraapp, docs_clients_web_and_ios_duplicated_sleep_metrics [EXTRACTED 1.00]
- **Python oracle to bit-exact Rust twin port pattern** — docs_python_to_rust_plan_golden_vector_port_playbook, tools_run_activity_model, crates_oura_models_src_activity, tools_run_cva_model, crates_oura_models_src_cva, crates_nssa_plumbing, docs_python_to_rust_plan_bit_exact_float32_mirroring [INFERRED 0.85]
- **Oura on-device TorchScript models run against synced data** — docs_activity_model_runner_aad_model, docs_algorithms_sleep_staging_nssa_stager, docs_algorithms_illness_detection_illness_detection_model, docs_cva_cardiovascular_age_cva_v1_model, docs_algorithms_sleepnet_sleepnet_models [EXTRACTED 1.00]
- **Flat dark-field icon identity built on one teal accent** — apps_ios_ouraapp_assets_xcassets_appicon_appiconset_icon_1024_app_icon, apps_ios_ouraapp_assets_xcassets_appicon_appiconset_icon_1024_teal_ring_emblem, apps_ios_ouraapp_assets_xcassets_appicon_appiconset_icon_1024_dark_background, apps_ios_ouraapp_assets_xcassets_appicon_appiconset_icon_1024_teal_accent_color [INFERRED 0.75]
- **iOS Activity tab day-report screen composition** — docs_screenshots_activity, docs_screenshots_activity_day_report_header, docs_screenshots_activity_metric_readouts, docs_screenshots_activity_movement_across_the_day_chart, docs_screenshots_activity_intensity_summary_grid, docs_screenshots_activity_sessions_list, apps_ios_ouraapp_reports_activityreport [INFERRED 0.85]
- **Historical-day Activity screen composition (header, refresh action, blank readouts, empty MET chart, intensity grid, sessions list)** — docs_screenshots_day_analysis_refresh_dark, docs_screenshots_day_analysis_refresh_dark_day_browser_header, docs_screenshots_day_analysis_refresh_dark_refresh_analysis_action, docs_screenshots_day_analysis_refresh_dark_analysis_updated_status_line, docs_screenshots_day_analysis_refresh_dark_blank_top_metric_readouts, docs_screenshots_day_analysis_refresh_dark_empty_movement_across_the_day_chart, docs_screenshots_day_analysis_refresh_dark_intensity_summary_grid, docs_screenshots_day_analysis_refresh_dark_sessions_list_row [INFERRED 0.85]
- **'Refresh analysis' UI affordance maps to DayReportView refresh button, note and DayAnalysisContext refresh call** — docs_screenshots_day_analysis_refresh_dark_refresh_analysis_action, docs_screenshots_day_analysis_refresh_dark_analysis_updated_status_line, apps_ios_ouraapp_reports_dayreportview_refreshbutton, apps_ios_ouraapp_reports_dayreportview_refreshnote, apps_ios_ouraapp_reports_dayanalysiscontext [INFERRED 0.85]
- **Home overview screen composition: header, digest verdict, day tag, unified sleep+activity card, vitals grid, sleep-debt card in one scroll** — docs_screenshots_overview_app_header, docs_screenshots_overview_digest_headline, docs_screenshots_overview_day_tag, docs_screenshots_overview_today_card, docs_screenshots_overview_vitals_grid, docs_screenshots_overview_sleep_debt_card [INFERRED 0.95]
- **Baseline-relative vital alerting: the core's digest sentence and the amber HRV delta/sparkline on the home screen express the same baseline comparison** — docs_screenshots_overview_digest_headline, docs_screenshots_overview_nightly_hrv_cell, crates_oura_summary_src_lib_make_digest, apps_ios_ouraapp_theme_obs_tone [INFERRED 0.85]
- **Ring pairing setup flow: on-screen pairing key entry feeds the desktop-minted key and the app-side connect/pair/sync path** — docs_screenshots_pairing_dark_image, apps_ios_ouraapp_ouraapp_syncview, apps_ios_ouraapp_ouraapp_syncview_pairingkey, crates_oura_cli_src_main_cmd_pair [INFERRED 0.85]
- **Ring-discovery failure guidance flow (not-found state, retry action, charger/Bluetooth preparation)** — docs_screenshots_pairing_help_light_ring_discovery_guidance, docs_screenshots_pairing_help_light_connect_and_sync_action, docs_screenshots_pairing_help_light_setup_preparation_checklist [INFERRED 0.75]
- **Pairing checklist: charger placement -> free Bluetooth -> active sync** — docs_screenshots_pairing_sync_dark_place_ring_on_charger_step, docs_screenshots_pairing_sync_dark_free_up_bluetooth_connection_step, docs_screenshots_pairing_sync_dark_sync_in_progress_step [EXTRACTED 1.00]
- **Per-night sleep report screen composition** — docs_screenshots_sleep_day_report_chrome, docs_screenshots_sleep_summary_strip, docs_screenshots_sleep_sleep_score_panel, docs_screenshots_sleep_sleep_stages_and_signals_panel, docs_screenshots_sleep_stage_distribution_panel, docs_screenshots_sleep_hr_hrv_by_stage_panel [INFERRED 0.85]
- **Support panel troubleshooting flow (pair ring, check/share diagnostics, review saved reports, reset local sync data)** — docs_screenshots_support_panel_dark_pairing_key, docs_screenshots_support_panel_dark_help_diagnostics, docs_screenshots_support_panel_dark_saved_reports, docs_screenshots_support_panel_dark_reset_local_sync [INFERRED 0.85]
- **Collapsed symptom-radar card composition: tagged header, tinted status headline, plain-language explanation, closed disclosure** — docs_screenshots_symptom_radar_collapsed_dark_symptom_radar_card, docs_screenshots_symptom_radar_collapsed_dark_status_label_line, docs_screenshots_symptom_radar_collapsed_dark_status_explanation_block, docs_screenshots_symptom_radar_collapsed_dark_view_details_disclosure [INFERRED 0.85]
- **Minor-signs assessment presentation (status + explanation + flagged biomarker rows)** — docs_screenshots_symptom_radar_dark_minor_signs_status, docs_screenshots_symptom_radar_dark_explanation_text, docs_screenshots_symptom_radar_dark_lowest_heart_rate_row, docs_screenshots_symptom_radar_dark_hrv_row [EXTRACTED 0.95]
- **Four overnight biomarker measurements rendered as label/value rows** — docs_screenshots_symptom_radar_dark_breathing_rate_row, docs_screenshots_symptom_radar_dark_lowest_heart_rate_row, docs_screenshots_symptom_radar_dark_hrv_row, docs_screenshots_symptom_radar_dark_temperature_row [EXTRACTED 1.00]
- **Progressive Disclosure Of Overnight Measurements And Personal Ranges** — docs_screenshots_symptom_radar_expanded_dark_details_disclosure_control, docs_screenshots_symptom_radar_expanded_dark_overnight_measurements_section, docs_screenshots_symptom_radar_expanded_dark_personal_range_line [INFERRED 0.85]
- **Symptom-radar deviation display: orange verdict header plus flagged (Above/Below usual, tinted) and unflagged (neutral) biometric rows grouped in one outlined card** — docs_screenshots_symptom_radar_light_minor_signs_verdict, docs_screenshots_symptom_radar_light_lowest_heart_rate_row, docs_screenshots_symptom_radar_light_heart_rate_variability_row, docs_screenshots_symptom_radar_light_breathing_rate_row, docs_screenshots_symptom_radar_light_temperature_change_row [INFERRED 0.85]
- **Personal-range baseline context: collapsed disclosure control plus 24-nights/30-days footnote defining the usual ranges behind every row** — docs_screenshots_symptom_radar_light_show_personal_ranges_action, docs_screenshots_symptom_radar_light_baseline_footnote, docs_screenshots_symptom_radar_light_biometric_deviation_rows [INFERRED 0.75]
- **Dashboard web activity-type icon set (custom 24x24 stroke glyphs per activity)** — dashboard_web_icons_act_cycling_icon, dashboard_web_icons_act_default_icon, dashboard_web_icons_act_kcal_icon, dashboard_web_icons_act_running_icon, dashboard_web_icons_act_strength_icon, dashboard_web_icons_act_swimming_icon, dashboard_web_icons_act_walking_icon, dashboard_web_icons_act_yoga_icon [EXTRACTED 0.95]
- **Dashboard web UI/status icon set (Phosphor 256x256 solid icons)** — dashboard_web_icons_arrow_left_icon, dashboard_web_icons_arrows_clockwise_icon, dashboard_web_icons_battery_high_icon, dashboard_web_icons_cpu_icon, dashboard_web_icons_dna_icon, dashboard_web_icons_drop_icon, dashboard_web_icons_flask_icon, dashboard_web_icons_heartbeat_icon, dashboard_web_icons_magnifying_glass_icon, dashboard_web_icons_moon_icon, dashboard_web_icons_person_simple_run_icon, dashboard_web_icons_ring_icon, dashboard_web_icons_terminal_icon, dashboard_web_icons_test_tube_icon, dashboard_web_icons_upload_simple_icon, dashboard_web_icons_user_icon, dashboard_web_icons_warning_icon, dashboard_web_icons_wind_icon [EXTRACTED 0.95]

## Communities (260 total, 48 thin omitted)

### Community 0 - "vendored torch-sys C++ API (torch_api_generated.cpp A)"
Cohesion: 0.00
Nodes (2120): atg_abs(), atg_abs_(), atg_abs_out(), atg_absolute(), atg_absolute_(), atg_absolute_out(), atg_acos(), atg_acos_() (+2112 more)

### Community 1 - "vendored torch-sys Rust bindings (c_generated.rs A)"
Cohesion: 0.00
Nodes (1360): atg_abs_(), atg_abs(), atg_abs_out(), atg_absolute(), atg_absolute_(), atg_absolute_out(), atg_acos(), atg_acos_() (+1352 more)

### Community 2 - "vendored torch-sys Rust bindings (c_generated.rs B)"
Cohesion: 0.00
Nodes (977): atg__adaptive_avg_pool2d(), atg_adaptive_avg_pool2d(), atg__adaptive_avg_pool2d_out(), atg_adaptive_avg_pool2d_out(), atg_adaptive_avg_pool3d(), atg__adaptive_avg_pool3d(), atg__adaptive_avg_pool3d_out(), atg_adaptive_max_pool1d() (+969 more)

### Community 3 - "vendored torch-sys Rust bindings (c_generated.rs C)"
Cohesion: 0.01
Nodes (322): atg__add_relu_scalar(), atg__add_relu_scalar_(), atg__add_relu_scalar_out(), atg_add_scalar_(), atg_add_scalar(), atg_add_scalar_out(), atg___and__(), atg_arange() (+314 more)

### Community 4 - "vendored torch-sys C++ API (torch_api_generated.cpp B)"
Cohesion: 0.01
Nodes (305): atg__add_relu_scalar(), atg__add_relu_scalar_(), atg__add_relu_scalar_out(), atg_add_scalar(), atg_add_scalar_(), atg_add_scalar_out(), atg___and__(), atg_baddbmm() (+297 more)

### Community 5 - "dashboard server (oura-cli dashboard + API)"
Cohesion: 0.03
Nodes (103): hex(), activity_log(), activity_log_file(), activity_log_path(), activity_log_slot(), ACTIVITY_MAX, activity_ring_caps_filters_and_clears(), APP_JS (+95 more)

### Community 6 - "sleep-score fitting and daily-build tools"
Cohesion: 0.05
Nodes (40): main(), nocturnal(), overnight_hr(), recovery_index_hours(), sleep_metrics(), main(), resolve_db(), engineer_seq() (+32 more)

### Community 7 - "oura-summary daily summary builder"
Cohesion: 0.04
Nodes (95): a_still_spell_hours_after_waking_does_not_extend_the_night(), aggregate_30s_to_5min(), asleep_regions(), asleep_span(), autonomic_by_stage(), battery_headline_prefers_the_newest_dated_reading(), battery_history(), BATTERY_HISTORY_DAYS (+87 more)

### Community 8 - "iOS Reports views + day-report screenshots"
Cohesion: 0.04
Nodes (65): DayAnalysisKind, activity, sleep, DayAnalysisRequest, ActivityReport, .body, BiomarkerRow, .body (+57 more)

### Community 9 - "oura-models incremental inference"
Cohesion: 0.05
Nodes (38): ActivityInference, Session, Settings, Global, Legacy, StepMotionDecoder, anchor_fp_of(), AnchorFp (+30 more)

### Community 10 - "vendored torch-sys torch_api.cpp core"
Cohesion: 0.02
Nodes (88): device_of_int(), atg_arange(), atg_arange_start(), atg_arange_start_step(), atg_bartlett_window(), atg_bartlett_window_periodic(), atg_blackman_window(), atg_blackman_window_periodic() (+80 more)

### Community 11 - "activity-model runner and epoch-time tools"
Cohesion: 0.05
Nodes (43): Event decoders ported from the native parser - validation status, Decoders emit _status unvalidated until a captured sample confirms the fields, libringeventparser byte layouts are the decoders' ground truth, Paired real_step events 0x7e/0x7f carrying the gait decoder input, Unvalidated decoders awaiting a real sample (sleep summaries, aohr, ambient, atlas), decoder_to_aad(), unpack_real_step(), bracket() (+35 more)

### Community 12 - "iOS Models.swift view models"
Cohesion: 0.08
Nodes (52): CachedSummary, Cardio, ClockDiag, .undated_reasons, ClockEpoch, clockHour(), clockLabel(), DailyStat (+44 more)

### Community 13 - "iOS OuraApp app shell and FFI bridge"
Cohesion: 0.05
Nodes (36): NSLock, AllDaysView, .body, BuildStamp, .body, ClockReport, DiagnosticsShare, OuraApp (+28 more)

### Community 14 - "vendored torch_api.cpp and stb_image"
Cohesion: 0.04
Nodes (41): stbi_failure_reason(), at_copy_data(), at_data_ptr(), at_defined(), at_device(), at_dim(), at_double_value_at_indexes(), at_free() (+33 more)

### Community 15 - "oura-models activity model"
Cohesion: 0.06
Nodes (60): ACCEPTABLE_LAST_HR_MISSING_MINUTES, activity_backend(), ANCHOR_AGREEMENT_FRACTION, ANCHOR_AGREEMENT_S, Args, as_float(), build_day_request(), build_signals() (+52 more)

### Community 16 - "oura-models CVA model and tests"
Cohesion: 0.07
Nodes (57): arg_parsing(), Args, build_segments(), CvaJson, decode_absolute_and_delta(), decode_cva_ppg_bodies(), decode_negative_signed24(), decode_trailing_marker_falls_back_to_delta() (+49 more)

### Community 17 - "vendored torch-sys C++ API (torch_api_generated.cpp C)"
Cohesion: 0.03
Nodes (63): atg_atleast_1d_sequence(), atg_atleast_2d_sequence(), atg_atleast_3d_sequence(), atg_block_diag(), atg_block_diag_out(), atg_broadcast_tensors(), atg_cartesian_prod(), atg_cat() (+55 more)

### Community 18 - "vendored stb_image"
Cohesion: 0.08
Nodes (51): stbi__convert_8_to_16(), stbi_convert_iphone_png_to_rgb(), stbi_convert_wchar_to_utf8(), stbi__cpuid3(), stbi__do_zlib(), stbi__fopen(), stbi_hdr_to_ldr_gamma(), stbi_hdr_to_ldr_scale() (+43 more)

### Community 19 - "vendored torch-sys lib.rs bindings"
Cohesion: 0.05
Nodes (35): at__amp_non_finite_check_and_unscale(), at_copy_(), at_copy_data(), at_dim(), at_free(), at_load_image_from_memory(), at_new_tensor(), at_print() (+27 more)

### Community 20 - "vendored stb_image_write"
Cohesion: 0.08
Nodes (50): stb_image_write_test, stbi__end_write_file(), stbi_flip_vertically_on_write(), stbi__start_write_callbacks(), stbi__start_write_file(), stbi_write_bmp(), stbi_write_bmp_core(), stbi_write_bmp_to_func() (+42 more)

### Community 21 - "iOS ring sync and BLE transport"
Cohesion: 0.08
Nodes (11): dlog(), IdleTimerLock, .holderSummary, Keychain, memLog(), RingSync, .hasIncompleteSync, .preferredPeripheralID (+3 more)

### Community 22 - "module: crates/oura-models/src/stress.rs"
Cohesion: 0.06
Nodes (50): ALLOWED_MERGE_GAP_MS, ANCHOR_AGREEMENT_FRACTION, ANCHOR_AGREEMENT_S, Args, AstdOutput, Baseline, BIN_WIDTH_MS, civil_from_days() (+42 more)

### Community 23 - "module: dashboard/README.md"
Cohesion: 0.06
Nodes (50): iOS screen-to-web-panel parity map (Today, Sleep, Cardiovascular, Blood Oxygen, Activity, Device & Data Health), Export raw ring data -> self-contained oura-ring-<date>.db (no auth key), open_oura upstream library (BLE protocol, sync, decoders, ported algorithms), open_health web dashboard guide (dashboard/README.md), Estimated active calories: sum(MET-1)*weight/60 over detected sessions, POST /api/feature (capability toggle), GET/POST /api/profile, GET/POST /api/ring-key (auth key export/import) (+42 more)

### Community 24 - "module: apps/ios/OuraApp/Components.swift"
Cohesion: 0.07
Nodes (34): activitySymbol(), actLabel(), monotonePath(), SessionRow, .body, Sparkline, .body, VitalCell (+26 more)

### Community 25 - "module: tools/run_sleep_model.py"
Cohesion: 0.06
Nodes (28): read_profile(), resolve_models_dir(), demographics(), NssaStager, build_segments(), decode_cva_ppg_bodies(), find_model(), load_profile() (+20 more)

### Community 26 - "module: tools/nssa_extract/lift.py"
Cohesion: 0.11
Nodes (20): b2d(), C(), COND(), cv(), d2b(), E(), fcmp_nzcv(), imm() (+12 more)

### Community 27 - "module: apps/ios/OuraApp/Reports.swift"
Cohesion: 0.10
Nodes (21): .analysisStages, clockAt(), hm2min(), hourTicks(), HypnoCanvas, nightWindow(), Polysomnograph, .body (+13 more)

### Community 28 - "module: apps/ios/OuraApp/Theme.swift"
Cohesion: 0.06
Nodes (32): Hypnogram, .body, MovementRidge, .body, .stats, .hypnogram, .header, .body (+24 more)

### Community 29 - "module: tools/ibi_correction.py"
Cohesion: 0.09
Nodes (14): correct_ibis(), _correct_ibis_python(), Entry, fcvtas(), fcvtzs(), _find_binary(), _hr(), IbiCorrection (+6 more)

### Community 30 - "module: apps/ios/OuraApp/Tests/StabilityTests.swift"
Cohesion: 0.09
Nodes (11): AnalysisRun, Benchmark, EventStore, Epoch, RingClock, Bracket, consistent, erratic (+3 more)

### Community 31 - "module: apps/ios/OuraApp/project-ci.yml"
Cohesion: 0.05
Nodes (47): ASSETCATALOG_COMPILER_GENERATE_SWIFT_ASSET_SYMBOL_EXTENSIONS, CODE_SIGN_ENTITLEMENTS, CODE_SIGN_STYLE, CURRENT_PROJECT_VERSION, DEVELOPMENT_TEAM, ENABLE_USER_SCRIPT_SANDBOXING, GENERATE_INFOPLIST_FILE, INFOPLIST_FILE (+39 more)

### Community 32 - "module: vendor/torch-sys/libtch/stb_image.h"
Cohesion: 0.13
Nodes (44): stbi__at_eof(), stbi__bmp_info(), stbi__bmp_parse_header(), stbi__bmp_test(), stbi__bmp_test_raw(), stbi__check_png_header(), stbi__get16le(), stbi__get32le() (+36 more)

### Community 33 - "module: apps/ios/OuraApp/BLETransport.swift"
Cohesion: 0.09
Nodes (5): BLETransport, .connectedPeripheralID, RingTransport, RingUUID, CoreBluetooth

### Community 34 - "module: crates/oura-cli/src/main.rs"
Cohesion: 0.12
Nodes (36): Cli, cmd_accel(), cmd_events(), cmd_feature_mode(), cmd_feature_status(), cmd_features(), cmd_info(), cmd_latest() (+28 more)

### Community 35 - "module: crates/oura-models/tests/stress_test.rs"
Cohesion: 0.11
Nodes (29): astd_event_detection(), ring_clock_dates_and_flags_undated(), a_quiet_day_returns_no_events_and_no_error(), an_out_of_range_sample_breaks_a_day_that_has_events(), anchor(), BIN, clusters_more_than_30_minutes_apart_stay_separate(), clusters_within_30_minutes_merge() (+21 more)

### Community 36 - "module: apps/ios/OuraApp/HealthExport.swift"
Cohesion: 0.11
Nodes (6): HealthExport, .enabled, PlannedWorkout, .syncID, .shareTypes, HealthExportTests

### Community 37 - "module: apps/ios/OuraApp/ModelCache.swift"
Cohesion: 0.10
Nodes (12): CvaModel, Result, ActivityDayEntry, FingerprintedEntry, FNV64, .hex, ModelCacheDigest, ModelCacheFile (+4 more)

### Community 38 - "module: crates/oura-summary/src/hourly_hr.rs"
Cohesion: 0.10
Nodes (36): Bar, bin_events(), BINS, bins_json(), bucket_start(), buckets_floor_to_the_local_hour(), buckets_floor_to_the_local_quarter_hour(), cached_clock() (+28 more)

### Community 39 - "module: tools/event_cache.py"
Cohesion: 0.08
Nodes (6): EventSource, UnitCache, EventCacheTests, insert(), make_db(), plain()

### Community 40 - "module: crates/nssa-plumbing/src/breath.rs"
Cohesion: 0.10
Nodes (41): main(), arange(), arange_matches_numpy_length_and_values(), band_bins(), BandBin, bandpass(), breath_series(), cabs() (+33 more)

### Community 41 - "module: apps/ios/OuraApp/RawData.swift"
Cohesion: 0.11
Nodes (17): RawData, Cache, Event, .date, Kind, .id, Page, Point (+9 more)

### Community 42 - "module: tools/nssa_ops.py"
Cohesion: 0.10
Nodes (19): biquad_cascade(), _cdiv(), create_windows(), _crem(), find_indices(), find_peaks(), _fma32(), forest() (+11 more)

### Community 43 - "module: dashboard/web/blood.js"
Cohesion: 0.13
Nodes (37): All markers panel grouped by panel with in/out-of-range legend, appendKids(), applyAttrs(), assignControl(), dashboard/web/blood.css, blood.db local PDF extraction and caching store, dashboard/web/blood.js blood page controller, boot() (+29 more)

### Community 44 - "module: dashboard/web/dna.js"
Cohesion: 0.14
Nodes (38): boot(), CAT_LABEL, CATEGORY_ORDER, clear(), dashboard/web/dna.js DNA page controller, esc(), extLink(), fetchPgs() (+30 more)

### Community 45 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.11
Nodes (26): createReader(), FfiConverterData, FfiConverterOptionString, FfiConverterRustBuffer, FfiConverterSequenceString, FfiConverterSequenceUInt16, FfiConverterTypePairReport, FfiConverterTypePairReport_lift() (+18 more)

### Community 46 - "module: tools/oura_protocol.py"
Cohesion: 0.13
Nodes (20): authenticate(), Command, describe_packet(), find_device(), get_events(), load_key(), main(), packet() (+12 more)

### Community 47 - "module: crates/nssa-plumbing/src/cache.rs"
Cohesion: 0.09
Nodes (27): acm1(), acm2(), Cache, cache_parses_entries_and_rejects_versions(), cache_path(), CACHE_VERSION, CacheStager, CacheStager<'a> (+19 more)

### Community 48 - "module: vendor/oura-store/src/storage.rs"
Cohesion: 0.09
Nodes (3): decode_stored_event(), now_unix(), Store

### Community 49 - "module: crates/oura-models/tests/activity_incremental_test.rs"
Cohesion: 0.14
Nodes (27): RunReport, clear_caches(), cold_run_seeding_prevents_whole_boot_tail(), DAY_DS, db_path(), FAKE_SERIAL, incremental_matches_cold_on_live_db(), insert() (+19 more)

### Community 50 - "module: vendor/oura-store/src/storage.rs"
Cohesion: 0.10
Nodes (18): decoded_events_preserve_capture_order_across_clock_reset(), DECODER_VERSION, events_dedup_and_cursor_roundtrip(), export_runs_beside_an_open_write_transaction(), failed_cursor_commit_rolls_back_entire_batch(), failed_insert_rolls_back_earlier_rows_and_cursor(), full_database_keeps_the_previous_checkpoint(), hex_bytes() (+10 more)

### Community 51 - "module: tools/nssa_inputs.py"
Cohesion: 0.10
Nodes (15): main(), real_streams(), synth_streams(), aggregate_5min(), build(), ibi_stream(), main(), collect_nssa_inputs() (+7 more)

### Community 52 - "module: apps/ios/OuraApp/IbiCorrection.swift"
Cohesion: 0.17
Nodes (9): .slots, IbiCorrection, Entry, RingBuf, .count, .isEmpty, State, .meprev (+1 more)

### Community 53 - "module: crates/ibi-correct/src/lib.rs"
Cohesion: 0.15
Nodes (14): CAP, correct_ibis(), CorrectedIbi, Entry, .ZERO, fcvtas(), fcvtzs(), hr() (+6 more)

### Community 54 - "module: vendor/torch-sys/build.rs"
Cohesion: 0.08
Nodes (23): bench_serial(), main(), TZ, download(), env_var_rerun(), extract(), get_pypi_wheel_url_for_aarch64_macosx(), LinkType (+15 more)

### Community 55 - "module: crates/oura-models/tests/activity_test.rs"
Cohesion: 0.11
Nodes (27): Matrix, activity_output_vs_golden(), activity_pipeline_inputs_match_python_oracle(), assert_row_eq(), captured_window(), ClockFacts, db_path(), DbFacts (+19 more)

### Community 56 - "module: dashboard/web/app.js"
Cohesion: 0.08
Nodes (32): ACT_ICON, BIOMARKER_LABEL, BIOMARKER_UNIT, CAP_ICON, copyText(), CURRENT_SERIAL, DASH_HEADERS, downloadRingKey() (+24 more)

### Community 57 - "module: tools/nssa_classifier.py"
Cohesion: 0.08
Nodes (7): main(), Forest, write_forest(), emit(), entries_from_row(), Native, unit_symbols()

### Community 58 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.12
Nodes (10): createWriter(), FfiConverter, FfiConverterBool, FfiConverterCallbackInterfaceBleWriter, FfiConverterCallbackInterfaceSyncProgressListener, FfiConverterInt32, FfiConverterPrimitive, uniffiFutureContinuationCallback() (+2 more)

### Community 59 - "module: crates/oura-models/src/illness.rs"
Cohesion: 0.07
Nodes (32): ANCHOR_AGREEMENT_FRACTION, ANCHOR_AGREEMENT_S, BEDTIME_TAG, DAY, DECISION, dft(), EPOCH_RESET_SLACK_DS, fft() (+24 more)

### Community 60 - "module: apps/ios/GOAL.md"
Cohesion: 0.09
Nodes (24): iOS app goal and design brief (GOAL.md), BLETransport.swift CoreBluetooth ring transport, apps/ios/spike/build_libtorch_ios.sh on-device torch runtime build, ModelRunner trait seam (web PythonRunner vs iOS NoModelRunner), Night Orbit radial view (dashed baselines, growing trace, event nodes, sweep hand), oura-link::Transport trait (btleplug feature-gated for iOS), OuraCore.xcframework: oura-core UniFFI bindings (summary_json, quick_summary_json, rmssd), thomas.md 'Quiet Ink' paper-and-ink design language (+16 more)

### Community 61 - "module: apps/ios/OuraApp/ModelProgress.swift"
Cohesion: 0.10
Nodes (4): SummaryCache, .url, ModelProgress, WorkGate

### Community 62 - "module: apps/ios/OuraApp/Diagnostics.swift"
Cohesion: 0.12
Nodes (4): DiagStore, Incident, .body, .live

### Community 63 - "module: apps/ios/OuraApp/Models.swift"
Cohesion: 0.13
Nodes (13): StagedNightEntry, NightRow, .durationS, .hasHypnogram, .hasSignals, .id, .isBedtimeManual, .stagingComplete (+5 more)

### Community 64 - "module: apps/ios/OuraApp/EventStore.swift"
Cohesion: 0.10
Nodes (16): Ev, Events, .isEmpty, Iterator, .last, ReadError, .description, open (+8 more)

### Community 65 - "module: apps/ios/OuraApp/SleepStaging.swift"
Cohesion: 0.14
Nodes (4): NssaInputs, Inputs, Row, NssaParityTests

### Community 66 - "module: crates/oura-cli/src/dna.rs"
Cohesion: 0.14
Nodes (28): build(), cache(), Cached, catalog_annotation(), catalog_path(), classify_genome(), dna_dir(), download() (+20 more)

### Community 67 - "module: crates/oura-models/tests/illness_test.rs"
Cohesion: 0.14
Nodes (25): int_array(), load_vector(), missing_env(), missing_vector(), skip(), test_env(), TEST_ENV, test_serial() (+17 more)

### Community 68 - "module: crates/oura-cli/src/activity_model.rs"
Cohesion: 0.09
Nodes (18): behavior(), mat(), MODEL_FILE, MODEL_VERSION, run(), scalar(), Session, Running Oura's activity-detection model on our data (+10 more)

### Community 69 - "module: apps/ios/OuraApp/HeartRate.swift"
Cohesion: 0.12
Nodes (21): .root, HourlyHeartRateSection, .axis, .body, .readout, .visible, HourlyHR, Bar (+13 more)

### Community 70 - "module: crates/oura-summary/src/research_export.rs"
Cohesion: 0.12
Nodes (29): add_marker(), artifact_flags(), artifacts_flag_range_and_jumps(), Beat, beat_times(), beats_walk_back_from_the_packet_stamp(), build(), bundle_name() (+21 more)

### Community 71 - "module: tools/run_illness_model.py"
Cohesion: 0.10
Nodes (16): predict_sub(), _bandpass(), _dominant_freq(), respiratory_rate(), respiratory_series(), _tachogram(), activity_by_day(), bed_windows() (+8 more)

### Community 72 - "module: crates/nssa-plumbing/src/clock.rs"
Cohesion: 0.11
Nodes (19): ANCHOR_AGREEMENT_FRACTION, ANCHOR_AGREEMENT_S, bisect_left(), Bracket, Consistent, Erratic, Stalled, build_epochs() (+11 more)

### Community 73 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.14
Nodes (7): FfiConverterTypeRingSession, FfiConverterTypeRingSession_lift(), FfiConverterTypeRingSession_lower(), RingSession, NoPointer, RingSessionProtocol, rustCall()

### Community 74 - "module: crates/oura-cli/src/blood.rs"
Cohesion: 0.11
Nodes (24): oura-cli crate (dashboard + CLI), BLOOD_DIR, ck_mb_mass_is_not_total_ck(), clean_name(), collection_date(), differential_rows_split_by_unit_hint(), DIP_SCALE, fallback_candidate_lines() (+16 more)

### Community 75 - "module: crates/oura-dna/src/vcf.rs"
Cohesion: 0.11
Nodes (20): build_report(), index_target(), resolve_target(), Target, Score, Trait, complement(), is_palindromic() (+12 more)

### Community 76 - "module: crates/oura-summary/src/ring_time.rs"
Cohesion: 0.17
Nodes (23): ANCHOR_AGREEMENT_FRACTION, ANCHOR_AGREEMENT_S, anchor_source(), audited_stalled_interval_with_hidden_and_decoded_reboots_marks_middle_ambiguous(), BOOT_ANCHOR_SLACK_DS, boot_just_past_first_post_stall_anchor_still_splits_the_stall(), erratic_counter_between_disagreeing_anchors_is_undated(), event() (+15 more)

### Community 77 - "module: tools/test_mobile_activity.py"
Cohesion: 0.09
Nodes (7): export_one(), main(), repair_activity_empty_peaks(), visit(), CliConfigTests, DayGuardTests, MobileActivityTests

### Community 78 - "module: vendor/torch-sys/libtch/stb_image.h"
Cohesion: 0.09
Nodes (29): load_jpeg_image(), resample_row_1(), stbi__blinn_8x8(), stbi__compute_y(), stbi__convert_16_to_8(), stbi__copyval(), stbi__float_postprocess(), stbi__hdr_convert() (+21 more)

### Community 79 - "module: vendor/torch-sys/libtch/stb_image_resize.h"
Cohesion: 0.09
Nodes (16): stbir__edge_wrap(), stbir__edge_wrap_slow(), stbir__encode_scanline(), stbir__filter_info, stbir__FP32, stbir__kernel_fn, stbir__linear_to_srgb(), stbir__linear_to_srgb_uchar() (+8 more)

### Community 80 - "module: tools/android_oura_key_extract.py"
Cohesion: 0.13
Nodes (17): adb_root_cat(), adb_root_shell(), adb_shell(), android_users(), binary_candidates_near_ring_configs(), find_app_dirs(), key_candidates_near_ring_configs(), looks_like_binary_key() (+9 more)

### Community 81 - "module: tools/nssa_plumbing_golden.py"
Cohesion: 0.10
Nodes (12): deltas(), f(), main(), breath_wrap(), collect_wrap(), stage_wrap(), build_config_params(), download_image() (+4 more)

### Community 82 - "module: crates/nssa-plumbing/tests/golden.rs"
Cohesion: 0.22
Nodes (23): bedtime_rows(), breath_series_matches_python(), clock(), clock_is_dated_matches_python(), collect_for(), collect_nssa_inputs_matches_python(), compare_night(), diff() (+15 more)

### Community 83 - "module: crates/oura-summary/src/lib.rs"
Cohesion: 0.13
Nodes (23): exe_built_utc(), mtime(), run_feature(), serve(), summary_token(), bedtime_overrides_path(), Demographics, demographics_are_per_ring_with_default_fallback() (+15 more)

### Community 84 - "module: crates/oura-dna/src/score.rs"
Cohesion: 0.20
Nodes (21): band_for(), count(), direct_match_dosage(), geno(), Match, Ambiguous, Dosage, Mismatch (+13 more)

### Community 85 - "module: crates/nssa-plumbing/src/grid.rs"
Cohesion: 0.12
Nodes (14): ceil_div(), ceil_div_follows_python_floor(), EPOCH_MS, grid_paints_by_cell_midpoint(), grid_stages(), score_window(), STAGE, Staged (+6 more)

### Community 86 - "module: crates/nssa-plumbing/src/inputs.rs"
Cohesion: 0.11
Nodes (18): acm_decode_matches_numpy_float32_order(), Beat, CLOCK_DRIFT_MS, collect_nssa_inputs(), decode_acm_period(), DS_SLACK, expand_ibi_event(), expand_temp_event() (+10 more)

### Community 87 - "module: crates/oura-core/src/lib.rs"
Cohesion: 0.11
Nodes (16): clock_rows(), empty_database_yields_empty_lists(), events_json(), is_rejected_history_cursor(), keeps_healthy_or_progressing_cursor(), missing_database_reports_an_error_object(), phone_anchor_event(), phone_anchor_requires_new_ring_time() (+8 more)

### Community 88 - "module: vendor/torch-sys/libtch/stb_image.h"
Cohesion: 0.17
Nodes (27): stbi__addsizes_valid(), stbi__bitcount(), stbi__bmp_load(), stbi__convert_format(), stbi__do_png(), stbi__get16be(), stbi__get32be(), stbi__getn() (+19 more)

### Community 89 - "module: vendor/torch-sys/src/lib.rs"
Cohesion: 0.07
Nodes (28): ati_bool(), ati_clone(), ati_device(), ati_double(), ati_double_list(), ati_free(), ati_generic_dict(), ati_generic_list() (+20 more)

### Community 90 - "module: apps/ios/OuraApp/IllnessModel.swift"
Cohesion: 0.17
Nodes (3): IllnessModel, IBIWorkspace, Nightly

### Community 91 - "module: vendor/torch-sys/src/lib.rs"
Cohesion: 0.09
Nodes (25): at_data_ptr(), at_load(), at_load_callback(), at_load_callback_with_device(), at_load_from_stream(), at_load_from_stream_callback(), at_load_image(), at_loadz_callback() (+17 more)

### Community 92 - "module: vendor/torch-sys/src/lib.rs"
Cohesion: 0.07
Nodes (26): at_autocast_decrement_nesting(), at_autocast_increment_nesting(), at_autocast_is_enabled(), at_autocast_set_enabled(), at_backward(), at_defined(), at_device(), at_double_value_at_indexes() (+18 more)

### Community 93 - "module: apps/ios/OuraApp/ActivityModel.swift"
Cohesion: 0.19
Nodes (4): ActivityModel, DayInputs, InferenceFailure, TimedRow

### Community 94 - "module: vendor/torch-sys/libtch/stb_image.h"
Cohesion: 0.22
Nodes (23): stbi__build_fast_ac(), stbi__build_huffman(), stbi__cleanup_jpeg(), stbi__decode_jpeg_header(), stbi__decode_jpeg_image(), stbi__err(), stbi__extend_receive(), stbi__free_jpeg_components() (+15 more)

### Community 96 - "module: crates/oura-cli/src/main.rs"
Cohesion: 0.08
Nodes (25): Command, Accel, Dashboard, Events, FeatureMode, Features, FeatureStatus, Game (+17 more)

### Community 97 - "module: dashboard/web/app.js"
Cohesion: 0.14
Nodes (25): actIcon(), activitySection(), apneaSvg(), browserTzOffset(), el(), fillDayHr(), heartSection(), hhmm() (+17 more)

### Community 98 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.17
Nodes (17): addResearchMarker(), backupDatabase(), coreVersion(), databaseIntegrity(), eventsJson(), exportDatabase(), FfiConverterDouble, FfiConverterInt64 (+9 more)

### Community 99 - "module: apps/ios/OuraApp/DayExport.swift"
Cohesion: 0.18
Nodes (10): DayExport, ActivitySection, Autonomic, .fileName, .isEmpty, Metrics, SleepSection, Timeline (+2 more)

### Community 100 - "module: crates/oura-cli/src/blood.rs"
Cohesion: 0.17
Nodes (22): assign(), backfill_serial(), blood_dir(), db_path_for(), default_health_dir(), empty_report(), ensure_profile_dirs(), expand_tilde() (+14 more)

### Community 101 - "module: apps/ios/OuraApp/WorkCoordinator.swift"
Cohesion: 0.11
Nodes (7): .connection, AnalysisRun, .cancelled, .current, .isCancelled, WorkCoordinator, .available

### Community 102 - "module: dashboard/web/app.js"
Cohesion: 0.15
Nodes (23): batteryRecordedLabel(), capIcon(), closeImportKeyDialog(), doFeature(), doSync(), exportRingKey(), fetchRingKey(), getDash() (+15 more)

### Community 103 - "module: tools/nssa_extract/export.py"
Cohesion: 0.17
Nodes (20): b2d(), main(), bitbranch(), branch(), chk(), sub(), sub2(), build() (+12 more)

### Community 104 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.21
Nodes (6): Data, FfiConverterUInt16, readBytes(), readDouble(), readFloat(), readInt()

### Community 105 - "module: crates/oura-dna/src/pgs.rs"
Cohesion: 0.17
Nodes (10): basename(), cell(), Columns, header_kv(), load(), open_reader(), parses_harmonized_columns_and_meta(), PgsMeta (+2 more)

### Community 106 - "module: docs/algorithms/daily-summaries-and-baselines.md"
Cohesion: 0.16
Nodes (18): Daily summaries, baselines and live Readiness, local/score_params.json persisted calibration consumed by all live scorers, daily_summary table: one row per bedtime night with metrics, baselines and n_history, Live scoring pipeline: oura sync, calibrate_scores, build_daily, score_readiness, Recovery Index: hours between the overnight resting-HR minimum and wake, Trailing-14-day personal baselines accrued nightly (hrv/rhr/temp/sleep/met), Algorithms (ecore port) - metric port status index, Oura's on-device ecore engine (libappecore.so) (+10 more)

### Community 107 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.12
Nodes (9): BleWriter, PairReport, SyncError, .errorDescription, Failed, Interrupted, Storage, SyncProgressListener (+1 more)

### Community 108 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.23
Nodes (4): writeBytes(), writeDouble(), writeFloat(), writeInt()

### Community 109 - "module: apps/ios/OuraApp/Models.swift"
Cohesion: 0.10
Nodes (20): CodingKeys, epochs, undated_nights, undated_reasons, warnings, CodingKeys, activity_daily, activity_profile (+12 more)

### Community 110 - "module: apps/ios/OuraApp/project.yml"
Cohesion: 0.10
Nodes (21): ASSETCATALOG_COMPILER_GENERATE_SWIFT_ASSET_SYMBOL_EXTENSIONS, CLANG_CXX_LANGUAGE_STANDARD, CODE_SIGN_ENTITLEMENTS, CODE_SIGN_STYLE, CURRENT_PROJECT_VERSION, DEVELOPMENT_TEAM, ENABLE_USER_SCRIPT_SANDBOXING, GENERATE_INFOPLIST_FILE (+13 more)

### Community 111 - "module: crates/oura-core/src/lib.rs"
Cohesion: 0.13
Nodes (8): BleWriter, cancellation_interrupts_rust_waiting_for_auth_reply(), FfiTransport, PairReport, RingSession, .FACTORY_RESET_REQUEST, SilentWriter, SyncReport

### Community 112 - "module: crates/oura-models/src/activity.rs"
Cohesion: 0.13
Nodes (9): DayRequest, InferenceUnavailable, load_graph(), tch_status(), TchActivity, TchStepDecoder, tensor_rows(), UnimplementedInference (+1 more)

### Community 113 - "module: crates/oura-summary/src/sleep_score.rs"
Cohesion: 0.17
Nodes (15): main(), a_textbook_night_scores_high(), adult(), Component, curve(), curve_clamps_outside_its_anchors(), duration_band(), duration_bands_follow_age() (+7 more)

### Community 114 - "module: vendor/torch-sys/libtch/stb_image_resize.h"
Cohesion: 0.22
Nodes (21): stbir__add_empty_ring_buffer_entry(), stbir__buffer_loop_downsample(), stbir__buffer_loop_upsample(), stbir__calculate_sample_range_upsample(), stbir__calculate_transform(), stbir__decode_and_resample_downsample(), stbir__decode_and_resample_upsample(), stbir__decode_scanline() (+13 more)

### Community 115 - "module: crates/nssa-plumbing/examples/plumbing_bench.rs"
Cohesion: 0.16
Nodes (8): load(), main(), Night, vectors(), main(), bed_capture(), ring_bedtimes(), EventRow

### Community 116 - "module: crates/oura-dna/src/lib.rs"
Cohesion: 0.19
Nodes (15): GenoInterp, TraitDef, catalog(), gvcf_reference_blocks_resolve_homref(), HEADER, interpret_trait(), Report, tmpdir() (+7 more)

### Community 117 - "module: crates/oura-models/src/illness.rs"
Cohesion: 0.17
Nodes (7): Anch, Bracket, Consistent, Erratic, Stalled, Clock, Epoch

### Community 118 - "module: tools/test_sleep_charts.cjs"
Cohesion: 0.10
Nodes (18): assert, axis, context, expectedFirstX, fs, gaps, hypno, lane (+10 more)

### Community 119 - "module: crates/oura-cli/src/motion_server.rs"
Cohesion: 0.16
Nodes (6): Client, forbidden(), handle(), header(), ok(), run()

### Community 120 - "module: apps/ios/OuraApp/ProfileSettings.swift"
Cohesion: 0.17
Nodes (7): EditableProfile, HealthProfile, HealthProfileImporter, ProfileSettingsView, .body, ProfileStore, .url

### Community 121 - "module: apps/ios/OuraApp/RingSync.swift"
Cohesion: 0.15
Nodes (12): Data, .hexString, DB, .url, Combine, Darwin, Foundation, HealthKit (+4 more)

### Community 122 - "module: crates/oura-models/src/illness.rs"
Cohesion: 0.15
Nodes (15): civil(), collect_raw(), day_index(), finite(), for_each_row(), nightly_biometrics(), open_db(), partition_point() (+7 more)

### Community 123 - "module: docs/screenshots/symptom-radar-dark.png"
Cohesion: 0.15
Nodes (19): Overnight measurements list (4 label/value rows, expanded by default), Row 'Breathing rate' = 14,2 br/min (neutral color, no flag), Section tag 'Symptom radar' (with monochrome waveform icon), Dark appearance (canvas RGB 19,17,16; warm red/orange ~RGB(216,100,72) alert accents), Explanation text 'Some overnight biometrics are outside your usual ranges.', Row 'Heart rate variability' = 32 ms flagged 'Below usual' in alert accent, Row 'Lowest heart rate' = 72 bpm flagged 'Above usual' in alert accent, Status line 'Minor signs' in warm red/orange accent (traffic light MINOR_SIGNS) (+11 more)

### Community 124 - "module: vendor/torch-sys/src/traits.rs"
Cohesion: 0.11
Nodes (11): &Box<[i64]>, [i64], &[i64], i64, IntListOption, IntListOption_, list_trait!, Option<T> (+3 more)

### Community 125 - "module: vendor/torch-sys/libtch/stb_image.h"
Cohesion: 0.26
Nodes (16): stbi__bit_reverse(), stbi__bitreverse16(), stbi__clamp(), stbi__compute_huffman_codes(), stbi__fill_bits(), stbi__idct_block(), stbi__parse_huffman_block(), stbi__parse_uncompressed_block() (+8 more)

### Community 126 - "module: vendor/torch-sys/src/io.rs"
Cohesion: 0.20
Nodes (10): main(), process(), ReadStream, tch_read_stream_destructor(), tch_read_stream_read(), tch_read_stream_seek_end(), tch_read_stream_seek_start(), tch_read_stream_stream_position() (+2 more)

### Community 127 - "module: tools/test_day_view.cjs"
Cohesion: 0.11
Nodes (13): absent, assert, data, dom, editBtn, editorForm, fs, { JSDOM } (+5 more)

### Community 128 - "module: vendor/torch-sys/libtch/stb_image.h"
Cohesion: 0.17
Nodes (14): stbi__compute_transparency(), stbi__compute_transparency16(), stbi__compute_y_16(), stbi__convert_format16(), stbi__create_png_image(), stbi__create_png_image_raw(), stbi__de_iphone(), stbi__expand_png_palette() (+6 more)

### Community 129 - "module: vendor/torch-sys/libtch/stb_image_resize.h"
Cohesion: 0.24
Nodes (18): stbir__calculate_coefficients_downsample(), stbir__calculate_coefficients_upsample(), stbir__calculate_filters(), stbir__calculate_memory(), stbir__calculate_sample_range_downsample(), stbir__contributors, stbir__get_coefficient(), stbir__get_coefficient_width() (+10 more)

### Community 130 - "module: crates/oura-models/src/activity.rs"
Cohesion: 0.24
Nodes (6): Bracket, Consistent, Erratic, Stalled, Clock, Epoch

### Community 131 - "module: crates/oura-models/src/illness.rs"
Cohesion: 0.19
Nodes (14): Args, J, Arr, Bool, Null, Num, Obj, Str (+6 more)

### Community 132 - "module: vendor/torch-sys/libtch/stb_image_resize.h"
Cohesion: 0.35
Nodes (16): stbir__choose_filter(), stbir_colorspace, stbir_datatype, stbir_edge, stbir_filter, stbir_resize(), stbir__resize_arbitrary(), stbir_resize_float() (+8 more)

### Community 133 - "module: vendor/torch-sys/libtch/torch_api.cpp"
Cohesion: 0.15
Nodes (17): ato_adam(), ato_adamw(), ato_add_parameters(), ato_free(), ato_rms_prop(), ato_set_learning_rate(), ato_set_learning_rate_group(), ato_set_momentum() (+9 more)

### Community 134 - "module: docs/screenshots/overview.png"
Cohesion: 0.16
Nodes (15): apps/ios/OuraApp SwiftUI app, SleepDebtCard, Remaining iOS-only and web-only feature gaps, overview.png - Open Oura home screen, dark-appearance iPhone screenshot: status bar (17:55, Dynamic Island, signal dots, Wi-Fi, battery); serif 'Open Oura' wordmark with a letter-spaced 'beta' badge plus profile and sync buttons; one prose digest line 'HRV -8%, resting HR +2 bpm. Recovery dipping, take it easy.'; a sun-icon day tag '2026-07-17'; one bordered card pairing SLEEP (moon icon, 8.8h, '23:04 -> 07:51', colour-coded sleep-stage bar) with ACTIVITY (walking icon, '1,400 steps . 115 kcal', movement line chart with a single spike); a 'VITALS' section holding a 2x2 grid of value+sparkline cells (NIGHTLY HRV 84 ms '-8% vs base' in amber, HEART RATE 73 bpm 'latest . 07-17 . 09:00', SKIN TEMP 34.9 C 'latest . 07-17', BLOOD O2 92 % 'latest . 07-17'); and the header of a 'SLEEP DEBT' card captioned 'past 14 days', cut off at the bottom edge, App header row: serif 'Open Oura' title, tracked lowercase 'beta' badge, circular profile button, circular sync/refresh button, Day tag: sun glyph with the tracked label and the ISO date '2026-07-17' identifying which day the card reports, Capture provenance for this screenshot: unretouched iPhone 17 Pro simulator capture (iOS 26.5, dark appearance) of the production SwiftUI app running the author's own Ring 5 data as synced to the local store, last sync 2026-07-17; no ring identifiers or keys shown, Sleep-debt card header visible at the bottom edge: moon-and-zzz glyph, tracked 'SLEEP DEBT' label, right-aligned 'past 14 days' range caption and chevron (value itself below the crop) (+7 more)

### Community 135 - "module: dashboard/web/ring.js"
Cohesion: 0.28
Nodes (15): clock block and per-night clock_source to separate clock anchoring from analysis bugs, batteryChart(), card(), clear(), 14-day wearing-coverage heatmap at hour resolution mapped through the ring clock, coverageHeatmap(), fmtAgo(), fmtDateTime() (+7 more)

### Community 136 - "module: crates/oura-cli/src/blood.rs"
Cohesion: 0.21
Nodes (16): Dir, Down, Mid, Up, hint(), marker_defs(), MarkerDef, match_def() (+8 more)

### Community 137 - "module: crates/oura-summary/src/symptoms.rs"
Cohesion: 0.26
Nodes (14): a_normal_night_is_quiet(), DEVIATION_Z, Marker, median(), MIN_BASELINE_NIGHTS, NightBiomarkers, one_biomarker_off_is_only_a_minor_sign(), robust_sd() (+6 more)

### Community 138 - "module: dashboard/web/app.js"
Cohesion: 0.22
Nodes (16): closePage(), dayAxis(), dayCard(), dayCursor(), dayKeys(), dayTitle(), exportDayJson(), fmtDay() (+8 more)

### Community 139 - "module: docs/clients-web-and-ios.md"
Cohesion: 0.23
Nodes (13): oura-core crate (iOS UniFFI core), oura-link crate (OuraClient transport-agnostic protocol client), oura-summary crate (shared summary), dashboard/web/app.js (web day/report page), Two clients, one core - web dashboard and iOS app map, Clinical sleep metrics and sleep debt are implemented twice (Rust and Swift) and must stay identical, ModelRunner trait used to inject models into the summary, iOS native BLE sync: CoreBluetooth transport driving the Rust RingSession over UniFFI (+5 more)

### Community 140 - "module: .github/workflows/ios-validation.yml"
Cohesion: 0.13
Nodes (15): jobs, simulator, runs-on, steps, timeout-minutes, if, name, run (+7 more)

### Community 141 - "module: vendor/torch-sys/libtch/torch_api_generated.cpp"
Cohesion: 0.13
Nodes (13): atg_index(), atg_index_put(), atg_index_put_(), atg__index_put_impl(), atg__index_put_impl_(), atg__index_put_impl_out(), atg_index_put_out(), atg_index_tensor_out() (+5 more)

### Community 142 - "module: vendor/torch-sys/src/lib.rs"
Cohesion: 0.13
Nodes (15): atm_create_class_(), atm_create_for_tracing(), atm_end_tracing(), atm_eval(), atm_forward(), atm_forward_(), atm_free(), atm_load() (+7 more)

### Community 143 - "module: docs/algorithms/sleep-staging.md"
Cohesion: 0.25
Nodes (12): apps/ios/OuraApp/NssaOps.c (C twins of the libalgos ops), TorchBridge.{h,mm} (on-device Torch bridge), Sleep staging: matching the official Oura app's hypnogram, Aggregating 30-second epochs into the official app's 5-minute chart blocks, Five native libalgos.so ops reimplemented (windows, find_indices, biquad cascade, find_peaks, classifier), NSSA sleep stager (sleepstaging_2_6_0, NssaPyTorchModel / PyTorchModelType.SLEEPSTAGING), Official Android staging pipeline: bedtime -> raw events -> ACM/IBI/temperature inputs -> model -> store -> 5-min display, sleep_acm_period (0x72) six-statistic ACM features in the model's column order (+4 more)

### Community 144 - "module: crates/oura-cli/src/blood.rs"
Cohesion: 0.19
Nodes (14): date_from_filename(), detect_lab(), extract_pdf_text(), extract_pdf_text_raw(), llm_fallback_markers(), merge_fallback_markers(), parse_llm_marker_json(), parse_pdf() (+6 more)

### Community 145 - "module: crates/oura-models/src/activity.rs"
Cohesion: 0.22
Nodes (8): behavior(), Date, format_at(), parse_date(), py_round(), py_round_int(), round_scaled_exact(), sessions_from()

### Community 146 - "module: apps/ios/OuraApp/Tests/StabilityTests.swift"
Cohesion: 0.22
Nodes (5): NssaInferenceSmokeTests, ResearchExportTests, OuraApp, SQLite3, XCTest

### Community 147 - "module: crates/oura-core/src/lib.rs"
Cohesion: 0.21
Nodes (6): cursor_marker_present(), drain_into_store(), drain_into_store_terminates_on_replayed_legacy_tail_and_withholds_cursor_on_batch_error(), IgnoreProgress, now_unix(), SyncProgressListener

### Community 148 - "module: crates/oura-core/src/lib.rs"
Cohesion: 0.23
Nodes (13): add_research_marker(), backup_database(), backup_round_trips_through_vacuum_into(), database_integrity(), export_database(), export_database_writes_a_self_contained_copy(), research_export(), sqlite_details_survive_ffi_classification() (+5 more)

### Community 149 - "module: docs/screenshots/symptom-radar-collapsed-dark.png"
Cohesion: 0.19
Nodes (13): Card header row: left-aligned uppercase tracked tag text with a leading small waveform-like glyph (x 44-166 pt, muted #A8A195) and a right-aligned ~10 pt monospaced date/value string (x 287-356 pt), Documented UI state: symptom radar collapsed - header, tinted status headline, explanation and a closed disclosure affordance are the entire content shown, Measured dark paper/ink rendering of this screen: canvas #131110 (3,112,862 of 3,162,132 pixels), hairlines #2C2925, text in ink #EFEBE2 / ink2 #CFC9BF / muted #A8A195, one accent orange #E07A4A; no card-vs-page fill difference, so hierarchy is carried by hairlines, spacing and type scale, Absent from this capture: the expandable detail section the disclosure would reveal - per-biomarker overnight measurements with units and above/below-usual flags, personal ranges per measurement, and an N-of-30-days data-sufficiency footnote, Screenshot: Symptom Radar card in collapsed state, dark appearance (1206x2622 px = phone simulator @3x, 402x874 pt logical); one bordered card on an otherwise empty dark canvas - visible content stops at y 429 pt, Centered navigation-bar title line in bright ink, ~13 pt glyph height (x 164-237 pt, centred on the 201 pt page axis); no back chevron and no trailing bar button detected, Large left-aligned heading line above the card at the 24 pt content margin (x 24-197 pt, ~25 pt tall glyphs, ink #EFEBE2); its characters were not transcribed - no OCR pass was available, iOS status bar strip (y 26-39 pt, glyphs spanning x 54-366 pt) - the only chrome above the content area (+5 more)

### Community 150 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.17
Nodes (11): UniffiInternalError, bufferOverflow, .errorDescription, incompleteData, rustPanic, unexpectedEnumCase, unexpectedNullPointer, unexpectedOptionalTag (+3 more)

### Community 151 - "module: apps/ios/OuraApp/ResearchExport.swift"
Cohesion: 0.26
Nodes (3): ResearchExportView, .body, Option

### Community 152 - "module: crates/oura-cli/src/blood.rs"
Cohesion: 0.23
Nodes (12): is_ref_cell(), numericish_value(), parse_cells(), parse_ref(), parse_scale_cells(), parse_value_unit(), ParsedCells, parses_reference_ranges() (+4 more)

### Community 153 - "module: crates/oura-dna/src/catalog.rs"
Cohesion: 0.24
Nodes (5): Catalog, cmp_band_max(), ScoreDef, ScoreDefSnp, Band

### Community 154 - "module: crates/oura-models/src/stress.rs"
Cohesion: 0.23
Nodes (6): Bracket, Consistent, Erratic, Stalled, Epoch, RingClock

### Community 155 - "module: crates/oura-models/tests/stress_test.rs"
Cohesion: 0.29
Nodes (10): db_path(), fingerprint_days(), fingerprint_golden(), first_difference(), golden_path(), json_matches_golden_vector(), json_matches_python_oracle_live(), live_output() (+2 more)

### Community 156 - "module: docs/cva-cardiovascular-age.md"
Cohesion: 0.29
Nodes (10): oura-protocol crate (event decoders), decode_cva_raw_ppg (0x81 PPG decoder), cva_raw_ppg_data event (BLE tag 0x81), Cardiovascular age from raw PPG (cva_raw_ppg_data to CVA model), cva_2_* cva-from-emb variant: needs 128-dim embeddings we cannot produce, demographics = [sex, height_m, age_years, ring_size] sourced from profile.json, cva_1_* raw-PPG cardiovascular-age model (newest decrypted asset), 0x81 delta-stream PPG decode: 0x80 absolute markers, 1500-sample segments, 50 Hz (+2 more)

### Community 157 - "module: crates/oura-summary/src/research_export.rs"
Cohesion: 0.17
Nodes (8): Stream, .ALL, Motion, RrIntervals, RrQuality, SkinTemperature, SleepMovement, Spo2Raw

### Community 158 - "module: crates/oura-summary/src/ring_time.rs"
Cohesion: 0.20
Nodes (6): Bracket, Consistent, Erratic, Stalled, Epoch, RingClock

### Community 159 - "module: dashboard/web/logs.js"
Cohesion: 0.29
Nodes (11): activity_log.jsonl persistent sidecar log next to the database (last 400 entries shown), clear(), entryRow(), fmtTime(), getLogs(), h(), KIND_LABEL, dashboard/web/logs.js log page controller (+3 more)

### Community 160 - "module: docs/algorithms/illness-detection.md"
Cohesion: 0.30
Nodes (11): Illness Detection (Symptom Radar) on-device model I/O reference, Sedentary/resting activity series lag one day behind the sleep series in the same column, Biomarker mean +/- k*std ranges with one-sided sign rules, Demographic group selection (MALE, FEMALE_NON_CYCLER, FOLLICULAR, LUTEAL), illness_detection_0_5_1 on-device PyTorch model (validator, preprocessor, runner, postprocessor), 30-day window orientation: index 0 = today, index 29 = oldest, Per-group 8-knot linear calibration then decision levels [0.0, 0.78, 0.85], Model error codes 301/302 map to MISSING_LAST_NIGHT_SLEEP / MISSING_SLEEP_DATA (+3 more)

### Community 161 - "module: vendor/torch-sys/libtch/torch_python.cpp"
Cohesion: 0.20
Nodes (5): ivalue, tch_module, thp_variable_check(), thp_variable_unpack(), thp_variable_wrap()

### Community 162 - "module: tools/run_models.py"
Cohesion: 0.35
Nodes (9): anchor(), unix_s(), events(), f32(), last_bedtime(), load(), main(), run_bdi() (+1 more)

### Community 165 - "module: apps/ios/OuraApp/Models.swift"
Cohesion: 0.18
Nodes (11): VitalKind, .caption, .decimals, .goodWhenPositive, heartRate, hrv, .id, oxygen (+3 more)

### Community 167 - "module: docs/python-to-rust-plan.md"
Cohesion: 0.24
Nodes (9): ibi-correct crate (ecore IBI correction port), nssa-plumbing crate (Rust port of the NSSA input/grid/cache half), crates/oura-models crate (in-process TorchScript models), ecore rr_correction_run_ex IBI correction and rr_validity_indicator_t codes, settings_fp (model asset hash, runner args, demographics, STATE_VERSION) forces a full recompute, profile.json keyed by ring serial; build_summary resolves the ring before loading demographics, Python to Rust port plan (tasks 1 and 2), Read-only DB probes that self-skip stale goldens instead of failing on data drift (+1 more)

### Community 168 - "module: crates/oura-models/src/illness.rs"
Cohesion: 0.25
Nodes (6): Features, IllnessModel, ModelInputs, ModelOutput, NoInference, TchIllnessModel

### Community 169 - "module: crates/oura-summary/src/ring_time.rs"
Cohesion: 0.20
Nodes (8): push(), Row, ClockSource, Anchor, Fallback, Projected, Undated, HistoryStats

### Community 170 - "module: docs/screenshots/symptom-radar-light.png"
Cohesion: 0.35
Nodes (11): symptom-radar-light.png — 1206x2622 iPhone simulator screenshot of the symptom radar panel in light appearance (cream #FBFAF6 background, near-black #26231E text), Footnote closing the card: "Based on 24 nights in the past 30 days" — the baseline window behind the usual-range comparison, Biometric deviation list: full-width divider at y=1131-1133 then four label/value rows (no row separators, no per-metric icons); value text is neutral when in range and tinted #C4472C when outside the personal range, Row "Breathing rate" — right-aligned value "14,2 br/min" in neutral text, no deviation caption (in range), Row "Heart rate variability" — value "32 ms" tinted #C4472C plus caption "Below usual" in the same tint, Depicted screen: iOS page with status bar (09:41, green charging battery), centered nav title "Overview", large title "Your health"; no tab bar or home indicator below the content, Row "Lowest heart rate" — value "72 bpm" tinted #C4472C plus caption "Above usual" in the same tint, Verdict block inside the card: orange (#EB6834) status glyph + orange label "Minor signs", then body copy "Some overnight biometrics are outside your usual ranges." (+3 more)

### Community 171 - "module: vendor/torch-sys/src/cuda.rs"
Cohesion: 0.29
Nodes (6): atc_cuda_device_count(), atc_cuda_is_available(), atc_cudnn_is_available(), atc_set_benchmark_cudnn(), atc_set_user_enabled_cudnn(), atc_user_enabled_cudnn()

### Community 172 - "module: crates/oura-cli/src/pyrunner.rs"
Cohesion: 0.36
Nodes (8): cmd_readiness_score(), cmd_sessions(), cmd_sleep_score(), model_path(), repo_root(), require_repo_root(), resolve_db(), venv_python()

### Community 173 - "module: .github/workflows/ios-validation.yml"
Cohesion: 0.20
Nodes (7): build-xcframework.sh script, concurrency, cancel-in-progress, group, name, permissions, contents

### Community 174 - "module: CLAUDE.md"
Cohesion: 0.31
Nodes (8): open_health repo guide for agents (CLAUDE.md), apps/ios/OuraApp/build_run.sh / build_run_torch.sh sim build scripts, docs/clients-web-and-ios.md feature-to-feature map, Native iOS client (apps/ios/OuraApp, SwiftUI on oura-core/UniFFI), Model seam: tools/run_*_model.py (PythonRunner) vs iOS TorchBridge + *Model.swift, crates/oura-cli/src/dashboard.rs dashboard server, crates/oura-summary build_summary() shared summary brain, Web dashboard client (dashboard/web + oura-cli)

### Community 175 - "module: apps/ios/OuraApp/BLETransport.swift"
Cohesion: 0.20
Nodes (9): BLEError, busy, .description, disconnected, notFound, noWriteCharacteristic, poweredOff, ringNotAdvertising (+1 more)

### Community 176 - "module: docs/incremental-recompute.md"
Cohesion: 0.29
Nodes (8): dashboard/web/ring.js (ring diagnostics page), Epoch-aware ring clock mapping with time_sync/rtc_beacon anchors and undated boots, iOS model caches keyed by store digest and input fingerprint, with per-model failure caching, Incremental model recompute, Dirty days = days newly dated by new rows union days overlapping anchor tail windows, Incremental model recompute engine (crates/oura-models/src/incremental.rs), Per-model sidecar caches: run state, skeleton columns and per-day units, Re-iterable streamed SQLite reader replacing the all-history array (99.2% peak-memory cut)

### Community 177 - "module: apps/ios/OuraApp/NssaOps.c"
Cohesion: 0.27
Nodes (5): c_rem(), eval_tree(), nssa_classifier_predict(), nssa_create_windows(), rd32()

### Community 178 - "module: crates/oura-cli/src/blood.rs"
Cohesion: 0.24
Nodes (10): build_report_json(), dedupes_by_file_hash(), ImportRow, marker_json(), MarkerRow, move_import_pdf_relocates_and_is_idempotent(), read_imports(), read_marker_rows() (+2 more)

### Community 179 - "module: crates/oura-cli/src/game.rs"
Cohesion: 0.27
Nodes (4): INDEX_HTML, run(), INDEX_HTML, run()

### Community 180 - "module: crates/oura-cli/src/main.rs"
Cohesion: 0.42
Nodes (8): cmd_rdata(), connect_by_serial(), drain_events_into_store(), rdata_probe(), rdata_recipe(), rdata_status_name(), rdata_sweep(), rdata_unlock()

### Community 181 - "module: crates/oura-models/src/illness.rs"
Cohesion: 0.31
Nodes (10): bandpass(), dominant_freq(), hanning(), interp(), mean(), median(), respiratory_rate(), sinc() (+2 more)

### Community 182 - "module: docs/ios/stability-validation.md"
Cohesion: 0.36
Nodes (8): Illustrative iOS storage-failure diagnostics fixture, Synthetic storage-failure diagnostics summary with retained-incident counts, iOS stability pass (build 26) validation record, System SQLite with FULL durability, batch+cursor commits and explicit integrity checks, Declared Rust lib-test and Swift spec counts for this checkout, vendor/oura-store crate (patched storage dependency), Reviewed vendored oura-store storage dependency, Vendored storage changes: system SQLite, WAL, full durability, streaming indexes, integrity checks

### Community 183 - "module: apps/ios/OuraApp/project.yml"
Cohesion: 0.22
Nodes (8): iOS, name, options, bundleIdPrefix, createIntermediateGroups, deploymentTarget, settings, targets

### Community 184 - "module: dashboard/web/app.js"
Cohesion: 0.31
Nodes (9): cap(), debtDuration(), debtStateCopy(), esc(), openSleepDebt(), renderIllness(), renderSleepDebt(), renderStress() (+1 more)

### Community 185 - "module: dashboard/web/app.js"
Cohesion: 0.28
Nodes (9): cmpBar(), cvaMissing(), metricCard(), num(), pill(), relAge(), renderCardio(), renderTiles() (+1 more)

### Community 186 - "module: dashboard/web/profile.js"
Cohesion: 0.25
Nodes (4): initProfileSwitcher(), PROFILE_RINGS, PROFILE_SERIAL, selectProfile()

### Community 187 - "module: docs/screenshots/symptom-radar-expanded-dark.png"
Cohesion: 0.31
Nodes (9): Symptom Radar Expanded (Dark) - iOS Dashboard Screenshot, 'Based on N nights in the past 30 days' Baseline Footnote, Per-Biomarker Measurement Row (name, value plus unit, out-of-range flag), Dark-Appearance Dashboard Styling With Monospaced Figures, 'Hide details' Disclosure Control (expanded, chevron up), 'Overnight Measurements' Expanded Section, 'Personal range: low to high unit' Comparison Line, Traffic-Light Status Headline With Plain-Language Explanation (+1 more)

### Community 188 - "module: vendor/torch-sys/libtch/torch_api.cpp"
Cohesion: 0.25
Nodes (4): at_load_from_stream(), at_resize_image(), ReadStreamAdapter, _stream_ptr

### Community 190 - "module: apps/ios/OuraApp/project.yml"
Cohesion: 0.25
Nodes (8): config, archive, run, test, config, schemes, OuraApp, targets

### Community 191 - "module: crates/oura-summary/src/lib.rs"
Cohesion: 0.32
Nodes (6): PythonRunner, RustRunner, ModelInputs, ModelOutputs, ModelRunner, NoModelRunner

### Community 192 - "module: crates/oura-summary/src/lib.rs"
Cohesion: 0.36
Nodes (6): hex_bytes(), history_duration_and_event_totals_exclude_counter_jumps_and_distinguish_raw_counts(), manual_bedtime_override_updates_summary_bounds_and_resets_cleanly(), raw_historical_ring_starts_withhold_ambiguous_stalled_nights_and_explain_why(), register_fixture_ring(), sleep_score_baselines_are_causal_exclude_naps_and_never_leak_future_nights()

### Community 193 - "module: crates/oura-summary/src/ring_time.rs"
Cohesion: 0.25
Nodes (5): Resolved, UndatedReason, AcceleratedCounter, AmbiguousRebootStall, MissingAnchor

### Community 194 - "module: docs/screenshots/pairing-help-light.png"
Cohesion: 0.36
Nodes (8): Pairing Help Screen Screenshot (Light Appearance), "Connect & sync" primary action (disabled until key is valid), "Help & diagnostics" grouped action card (export, research export, restore, raw data, technical reports, reset/factory-reset), Light-appearance capture of the pairing UI (iPhone 17 Pro / iOS 26.5 simulator), Pairing key entry field with reveal toggle and 32-hex validation hint, iOS "Pair your ring" pairing screen, Ring-discovery guidance ("Your ring wasn't found" connection-issue card), Pairing preparation checklist rows (ring on charger next to iPhone; free the Bluetooth link)

### Community 195 - "module: docs/screenshots/pairing-sync-dark.png"
Cohesion: 0.32
Nodes (8): Pairing & Sync Screenshot (Active Sync, Dark Mode), Checklist step 2: 'Free up the Bluetooth connection' — turn off Bluetooth on other phones using the Oura app, Oura app (named in on-screen guidance copy), Pair your ring — pairing/sync screen shown mid-sync (dark iOS UI, nav title 'Your ring', Done button), 'Pause sync' button (visible only while sync is busy), Checklist step 1: 'Place your ring on its charger' — 'Keep it close to this iPhone.', Active state card: 'Sync in progress' — 'Looking for your ring nearby...', keep-app-open/auto-resume note; rendered as an elevated full-width dark card, 'Troubleshooting & diagnostics' navigation link row

### Community 196 - "module: crates/ibi-correct/Cargo.toml"
Cohesion: 0.32
Nodes (8): ibi-correct, nssa-plumbing, oura-cli, oura-core, oura-dna, oura-models, oura-store, oura-summary

### Community 197 - "module: apps/ios/OuraApp/Reports.swift"
Cohesion: 0.29
Nodes (7): CodingKeys, hrDeep, hrLight, hrRem, hrvDeep, hrvLight, hrvRem

### Community 198 - "module: docs/spo2-calibration.md"
Cohesion: 0.38
Nodes (7): oura-analysis upstream crate (ported ecore primitives), Ported ecore primitives in oura-analysis::ported (hrv, spo2, baseline, temperature, metabolic, sleep_debt), SpO2: turning the ring's R-ratio into a percentage, Per-hardware SpO2 coefficient sets (gen4/oreo vs cooper), default gen4/oreo, The summary pipeline converts r in Rust via the ported ecore polynomial (no shell-out), spo2_r_pi_event (tag 0x8b) carries the r ratio and perfusion index, not a percentage, SpO2(%) = a*r^2 + b*r + c clamped to 85-100

### Community 199 - "module: crates/oura-core/src/lib.rs"
Cohesion: 0.38
Nodes (5): minted_keys_are_not_constant(), minted_keys_round_trip_through_hex(), parse_key(), random_key(), to_hex()

### Community 201 - "module: crates/oura-models/src/stress.rs"
Cohesion: 0.33
Nodes (6): AstdError, IntOverflow, OppositeTypeOverlap, Validator, raised(), validate()

### Community 202 - "module: docs/profiles.md"
Cohesion: 0.43
Nodes (6): dashboard/web/profile.js (shared profile switcher), Blood panel: local PDF import, reference-range status, trends and attention list (web-only), User profiles (two-person dashboard) specification, Blood imports tagged with a ring serial, plus assign and marker-history join, Per-profile blood PDF directories keyed by ring serial; assign moves the file too, Legacy serial='' rows backfill onto the ring with the smallest added_unix

### Community 203 - "module: vendor/oura-store/src/error.rs"
Cohesion: 0.33
Nodes (4): Error, Sqlite, Storage, Result

### Community 204 - "module: vendor/torch-sys/libtch/torch_api.cpp"
Cohesion: 0.29
Nodes (4): at_save_multi_to_stream(), at_save_to_stream(), WriteStreamAdapter, _stream_ptr

### Community 205 - "module: apps/ios/OuraApp/Assets.xcassets/AppIcon.appiconset/icon-1024.png"
Cohesion: 0.40
Nodes (5): Oura iOS App Icon Master Image (icon-1024.png), Concentric Ring Motif (ring enclosing centre dot, mirror-symmetric), Near-Black Vignetted Background (mean RGB 13,15,19), Single Teal Accent Colour (mean RGB 40,179,162), Centered Teal Ring Emblem (annulus plus filled centre disc)

### Community 206 - "module: apps/ios/OuraApp/project.yml"
Cohesion: 0.33
Nodes (6): targets, build, platform, settings, type, OuraApp

### Community 207 - "module: apps/ios/OuraApp/project.yml"
Cohesion: 0.33
Nodes (6): target, dependencies, platform, settings, type, OuraAppTests

### Community 208 - "module: crates/oura-models/src/illness.rs"
Cohesion: 0.40
Nodes (6): build_series(), col_of(), finite64(), Night, night_val(), Series

### Community 209 - "module: tools/extract_oura_realm_key.js"
Cohesion: 0.33
Nodes (3): fs, realm, [realmPath, serial, outPath]

### Community 210 - "module: apps/ios/OuraApp/project.yml"
Cohesion: 0.40
Nodes (5): codeSign, embed, framework, sdk, dependencies

### Community 211 - "module: apps/ios/OuraApp/project.yml"
Cohesion: 0.40
Nodes (5): sources, sources, buildPhase, compilerFlags, path

### Community 213 - "module: dashboard/web/app.js"
Cohesion: 0.60
Nodes (5): fetchRings(), openRings(), ringName(), selectRing(), updateRingButton()

### Community 214 - "module: vendor/torch-sys/src/python.rs"
Cohesion: 0.70
Nodes (4): C_pyobject, thp_variable_check(), thp_variable_unpack(), thp_variable_wrap()

### Community 216 - "module: apps/ios/generated/oura_core.swift"
Cohesion: 0.50
Nodes (4): InitializationResult, apiChecksumMismatch, contractVersionMismatch, ok

### Community 217 - "module: crates/oura-dna/src/lib.rs"
Cohesion: 0.50
Nodes (4): RecMode, HomRef, NoCall, Variant

### Community 218 - "module: dashboard/web/app.js"
Cohesion: 0.67
Nodes (4): batteryChart(), d0TZ(), hhmmOf(), ymdOf()

### Community 219 - "module: .github/workflows/ios-validation.yml"
Cohesion: 0.50
Nodes (4): on, pull_request, push, branches

## Ambiguous Edges - Review These
- `SessionRow` → `"sessions" section: detected workout/activity session rows, or the empty-day line when none were detected`  [AMBIGUOUS]
  docs/screenshots/activity.png · relation: conceptually_related_to
- `.symptomRadar` → `Symptom Radar (on-device overnight-biometrics illness-signs assessment)`  [AMBIGUOUS]
  docs/screenshots/symptom-radar-dark.png · relation: semantically_similar_to
- `Polysomnograph` → `'overnight signals' model-free fallback (signal lanes only, no hypnogram, analysis unavailable for the night)`  [AMBIGUOUS]
  docs/screenshots/sleep.png · relation: implements
- `BiomarkerRow` → `Overnight measurements list (4 label/value rows, expanded by default)`  [AMBIGUOUS]
  docs/screenshots/symptom-radar-dark.png · relation: semantically_similar_to
- `GET /api/summary` → `dashboard/web/blood.js blood page controller`  [AMBIGUOUS]
  dashboard/web/blood.html · relation: references
- `GET /api/summary` → `dashboard/web/dna.js DNA page controller`  [AMBIGUOUS]
  dashboard/web/dna.html · relation: references
- `illness_detection_0_5_1.pt illness model` → `Symptom radar panel (#illness-panel)`  [AMBIGUOUS]
  dashboard/web/index.html · relation: references
- `crates/oura-models crate (in-process TorchScript models)` → `tch static library target`  [AMBIGUOUS]
  vendor/torch-sys/libtch/CMakeLists.txt · relation: conceptually_related_to
- `App screenshots provenance` → `Support Panel Screenshot (iOS dark appearance, iPhone 17 Pro simulator; shows Your ring sheet: pairing key entry, Help & diagnostics, saved technical reports, reset local sync data)`  [AMBIGUOUS]
  docs/screenshots/support-panel-dark.png · relation: references
- `Concentric Ring Motif (ring enclosing centre dot, mirror-symmetric)` → `Smart-Ring / Wearable Track Symbolism (intended reading)`  [AMBIGUOUS]
  apps/ios/OuraApp/Assets.xcassets/AppIcon.appiconset/icon-1024.png · relation: rationale_for
- `Pairing Help Screen Screenshot (Light Appearance)` → `Pairing preparation checklist rows (ring on charger next to iPhone; free the Bluetooth link)`  [AMBIGUOUS]
  docs/screenshots/pairing-help-light.png · relation: references
- `sleep.png - Sleep report screenshot (iOS day report, Sleep tab, dark theme)` → `'overnight signals' model-free fallback (signal lanes only, no hypnogram, analysis unavailable for the night)`  [AMBIGUOUS]
  docs/screenshots/sleep.png · relation: references
- `Large left-aligned heading line above the card at the 24 pt content margin (x 24-197 pt, ~25 pt tall glyphs, ink #EFEBE2); its characters were not transcribed - no OCR pass was available` → `The only content panel: a single rounded card with a 1 px hairline border in #2C2925, bounds x 24-377 pt / y 213-429 pt, flat #131110 fill indistinguishable from the page, 18 pt inner padding; nothing rendered below y 429 pt (no tab bar, no sibling cards)`  [AMBIGUOUS]
  docs/screenshots/symptom-radar-collapsed-dark.png · relation: conceptually_related_to
- `Verdict block inside the card: orange (#EB6834) status glyph + orange label "Minor signs", then body copy "Some overnight biometrics are outside your usual ranges."` → `Collapsed-disclosure affordance: plain grey text action "Show personal ranges" (no switch/toggle control rendered), i.e. personal-range details are hidden in this state`  [AMBIGUOUS]
  docs/screenshots/symptom-radar-light.png · relation: conceptually_related_to

## Knowledge Gaps
- **331 isolated node(s):** `CoreBluetooth`, `poweredOff`, `notFound`, `noWriteCharacteristic`, `disconnected` (+326 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1342 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **48 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `tensor` connect `vendored torch-sys C++ API (torch_api_generated.cpp A)` to `module: vendor/torch-sys/libtch/torch_python.cpp`, `vendored torch-sys C++ API (torch_api_generated.cpp B)`, `vendored torch-sys torch_api.cpp core`, `module: vendor/torch-sys/libtch/torch_api_generated.cpp`, `vendored torch-sys C++ API (torch_api_generated.cpp C)`?**
  _High betweenness centrality (0.222) - this node is a cross-community bridge._
- **What connects `CoreBluetooth`, `poweredOff`, `notFound` to the rest of the system?**
  _331 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `vendored torch-sys C++ API (torch_api_generated.cpp A)` be split into smaller, more focused modules?**
  _Cohesion score 0.0018783686569641969 - nodes in this community are weakly interconnected._
- **Why does `Foundation` connect `module: apps/ios/OuraApp/RingSync.swift` to `module: apps/ios/OuraApp/BLETransport.swift`, `module: crates/oura-cli/src/activity_model.rs`, `module: apps/ios/OuraApp/ModelCache.swift`, `module: apps/ios/OuraApp/HeartRate.swift`, `iOS Reports views + day-report screenshots`, `module: apps/ios/OuraApp/RawData.swift`, `module: apps/ios/generated/oura_core.swift`, `iOS Models.swift view models`, `module: apps/ios/generated/oura_core.swift`, `module: docs/algorithms/sleep-staging.md`, `module: docs/incremental-recompute.md`, `module: apps/ios/OuraApp/IllnessModel.swift`, `module: apps/ios/OuraApp/ModelProgress.swift`, `module: apps/ios/OuraApp/Tests/StabilityTests.swift`?**
  _High betweenness centrality (0.052) - this node is a cross-community bridge._
- **Should `vendored torch-sys Rust bindings (c_generated.rs A)` be split into smaller, more focused modules?**
  _Cohesion score 0.0029379349094523924 - nodes in this community are weakly interconnected._

### Low-confidence Hints
_AMBIGUOUS edges — the extractor was unsure. Verify before acting on these._

- **What is the exact relationship between `SessionRow` and `"sessions" section: detected workout/activity session rows, or the empty-day line when none were detected`?**
  _Edge tagged AMBIGUOUS (relation: conceptually_related_to) - confidence is low._
- **What is the exact relationship between `.symptomRadar` and `Symptom Radar (on-device overnight-biometrics illness-signs assessment)`?**
  _Edge tagged AMBIGUOUS (relation: semantically_similar_to) - confidence is low._