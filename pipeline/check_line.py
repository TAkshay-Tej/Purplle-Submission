import cv2

cap = cv2.VideoCapture("clips/CAM 3.mp4")

ret, frame = cap.read()

cap.release()

cv2.line(
    frame,
    (0, 300),
    (frame.shape[1], 300),
    (0, 0, 255),
    3
)

cv2.imwrite("check_line.jpg", frame)

print("Saved check_line.jpg")
print("Frame size:", frame.shape)