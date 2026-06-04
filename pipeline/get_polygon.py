import cv2
import argparse
import os
import numpy as np

parser = argparse.ArgumentParser()
parser.add_argument("--video", required=True, help="Path to video file")
args = parser.parse_args()

# --- BULLETPROOF WINDOWS PATH NORMALIZATION ---
# 1. Clean accidental enclosing quotes
raw_path = args.video.strip("'\"")
# 2. Force resolve to absolute, native operating system pathing
normalized_path = os.path.abspath(raw_path)

print(f"[DEBUG] Attempting to initialize stream at: {normalized_path}")

if not os.path.exists(normalized_path):
    print(f"[ERROR] OS cannot find file file at: {normalized_path}")
    print("        Double check your folder names and file extensions!")
    exit(1)

cap = cv2.VideoCapture(normalized_path)
if not cap.isOpened():
    print(f"[ERROR] OpenCV failed to open codec container for: {normalized_path}")
    exit(1)

points = []

def click_event(event, x, y, flags, param):
    if event == cv2.EVENT_LBUTTONDOWN:
        points.append([x, y])
        print(f"Point registered: [{x}, {y}]")
        
        # Redraw tracking frame with visual feedback markers
        img_copy = first_frame.copy()
        for pt in points:
            cv2.circle(img_copy, (pt[0], pt[1]), 5, (0, 0, 255), -1)
        if len(points) > 1:
            cv2.polylines(img_copy, [np.array(points, np.int32)], False, (180, 50, 140), 2)
        cv2.imshow("Coordinate Mapping Mode", img_copy)

ret, first_frame = cap.read()
if not ret or first_frame is None:
    print("[ERROR] Dropped initial video frame. Check your file format permissions.")
    cap.release()
    exit(1)

print("\n=======================================================")
print("  INSTRUCTIONS:")
print("  1. Left-click 4 points on the door boundary threshold.")
print("  2. Press 'c' to copy the coordinates array format.")
print("  3. Press 'q' or 'ESC' to close the execution frame.")
print("=======================================================\n")

cv2.namedWindow("Coordinate Mapping Mode", cv2.WINDOW_NORMAL)
cv2.imshow("Coordinate Mapping Mode", first_frame)
cv2.setMouseCallback("Coordinate Mapping Mode", click_event)

while True:
    key = cv2.waitKey(1) & 0xFF
    if key == ord('q') or key == 27:
        break
    elif key == ord('c'):
        if len(points) >= 3:
            print(f"\nYour complete numpy polygon coordinate map configuration:")
            print(f"np.array({points}, dtype=np.int32)\n")
        else:
            print(f"[WARN] Select at least 3 points before generating an array (Current: {len(points)}).")

cap.release()
cv2.destroyAllWindows()
