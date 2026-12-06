"""Convert a standard YOLOv8/v11 detect checkpoint that you are authorized to use.
Never load an untrusted .pt file: PyTorch checkpoints may execute arbitrary code.
Install ultralytics and onnx in an isolated environment first.
"""
import argparse, json, zipfile
from pathlib import Path

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('weights',type=Path);p.add_argument('--size',type=int,default=640)
    p.add_argument('--output',type=Path,default=Path('royale-model.zip'))
    args=p.parse_args()
    if args.size not in (320,416,480,640,960):p.error('Unsupported input size')
    from ultralytics import YOLO
    import onnx
    m=YOLO(str(args.weights))
    if m.task!='detect':raise ValueError('Only object detection models are supported')
    labels=[str(m.names[i]) for i in range(len(m.names))]
    path=Path(m.export(format='onnx',imgsz=args.size,dynamic=False,simplify=False,nms=False,opset=17,device='cpu'))
    onnx.checker.check_model(str(path))
    with zipfile.ZipFile(args.output,'w',zipfile.ZIP_DEFLATED) as z:
        z.write(path,'model.onnx');z.writestr('labels.json',json.dumps(labels,ensure_ascii=False))
    print(args.output)
if __name__=='__main__':main()
