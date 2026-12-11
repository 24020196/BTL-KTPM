"""Chạy một thí nghiệm thành tiến trình riêng: python run.py <thí nghiệm> <profile> <số lượt>.

Tách khỏi kernel của notebook vì kernel phiên tương tác trên Kaggle có thể chết giữa chừng;
khi đó phần đo vẫn chạy tiếp và notebook chỉ cần nối lại để theo dõi.
"""
import importlib
import os
import shutil
import sys

DATASET = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, DATASET)

import harness  # noqa: E402


def main(experiment, profile, reps):
    out_dir = f"/kaggle/working/compare/{experiment}"
    harness.setup_machine()
    data_dir = harness.copy_to_local_disk(DATASET)
    print(harness.environment_info(data_dir))
    try:
        if experiment in ("e2", "e3", "e4", "e5", "e6"):  # có phần đo riêng nên nằm trong module riêng
            importlib.import_module(experiment).run(data_dir, out_dir, profile=profile, reps=reps)
        else:
            variants = {"e1": [harness.PHASE1, harness.PHASE2]}[experiment]
            harness.run_experiment(experiment, variants, data_dir, out_dir, profile=profile, reps=reps)
        print("HOÀN TẤT")
    finally:
        # Đóng gói cả khi lỗi giữa chừng để tải được phần đã đo.
        if os.path.isdir(out_dir):
            shutil.make_archive(f"/kaggle/working/{experiment}", "zip", out_dir)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], int(sys.argv[3]))
