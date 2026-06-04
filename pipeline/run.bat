@echo off
setlocal enabledelayedexpansion

set START=2026-04-10T11:00:00+00:00

echo =================================================
echo Starting Master Store Intelligence Pipeline...
echo =================================================

if exist events.jsonl del events.jsonl

:: ===================================================
:: RUN PIPELINE FOR STORE 1 (STORE_BLR_002)
:: ===================================================
echo.
echo ^>^>^> PROCESSING SITE: STORE_BLR_002 (Store 1) ^calc_depth^calc_depth
python detect.py --video "clips/Store 1/CAM 3 - entry.mp4" --camera CAM_3 --store STORE_BLR_002 --start %START% --type entry
python detect.py --video "clips/Store 1/CAM 1 - zone.mp4"  --camera CAM_1 --store STORE_BLR_002 --start %START% --type floor
python detect.py --video "clips/Store 1/CAM 2 - zone.mp4"  --camera CAM_2 --store STORE_BLR_002 --start %START% --type floor
python detect.py --video "clips/Store 1/CAM 5 - billing.mp4" --camera CAM_5 --store STORE_BLR_002 --start %START% --type billing

:: ===================================================
:: RUN PIPELINE FOR STORE 2 (STORE_HYD_001)
:: ===================================================
echo.
echo ^>^>^> PROCESSING SITE: STORE_HYD_001 (Store 2) ^calc_depth^calc_depth
python detect.py --video "clips/Store 2/entry 1.mp4" --camera ENTRY_1 --store STORE_HYD_001 --start %START% --type entry
python detect.py --video "clips/Store 2/entry 2.mp4" --camera ENTRY_2 --store STORE_HYD_001 --start %START% --type entry
python detect.py --video "clips/Store 2/zone.mp4"    --camera ZONE    --store STORE_HYD_001 --start %START% --type floor
python detect.py --video "clips/Store 2/billing_area.mp4" --camera BILLING_AREA --store STORE_HYD_001 --start %START% --type billing

echo.
echo =================================================
echo Video Processing Complete. Syncing logs...
echo =================================================

:: Fire your python synchronization script to push data into the Java Server
python send_events.py

echo All tasks completed successfully.
pause
