"""Generate a test-only ONNX package that ALWAYS emits two fake card detections.

Requires onnx 1.17.0; onnxruntime 1.20.0 optionally verifies CPU inference.
No upstream model weights are read. This fixture must not be used to play a game.
"""
import argparse
import json
from pathlib import Path
import zipfile

import onnx
from onnx import TensorProto, helper


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--verify", action="store_true")
    args = parser.parse_args()
    # Channel-first raw YOLO layout [1, 4+C, N]; NMS removes the second box.
    rows = [
        [12, 12.5, 25], [12, 12.5, 25], [10, 10, 5], [10, 10, 5],
        [.95, .8, .1], [.02, .05, .91],
    ]
    values = [v for row in rows for v in row]
    tensor = helper.make_tensor("fake", TensorProto.FLOAT, [1, 6, 3], values)
    constant = helper.make_node("Constant", [], ["predictions"], value=tensor)
    graph = helper.make_graph(
        [constant], "test_fixture_only",
        [helper.make_tensor_value_info("images", TensorProto.FLOAT, [1, 3, 32, 32])],
        [helper.make_tensor_value_info("predictions", TensorProto.FLOAT, [1, 6, 3])],
    )
    model = helper.make_model(graph, opset_imports=[helper.make_opsetid("", 17)], ir_version=9)
    onnx.checker.check_model(model)
    raw = model.SerializeToString()
    if args.verify:
        import numpy as np
        import onnxruntime as ort
        session = ort.InferenceSession(raw, providers=["CPUExecutionProvider"])
        output = session.run(None, {"images": np.zeros((1, 3, 32, 32), np.float32)})[0]
        np.testing.assert_array_equal(output, np.array([rows], dtype=np.float32))
        print("ONNX fixture: CPU inference returned expected float [1,6,3] values")
    with zipfile.ZipFile(args.output, "w", zipfile.ZIP_DEFLATED) as out:
        out.writestr("model.onnx", raw)
        out.writestr("labels.json", json.dumps(["Knight", "Giant"], ensure_ascii=False))
    print(args.output)


if __name__ == "__main__":
    main()
