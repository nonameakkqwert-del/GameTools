package io.royaletracker.app;
public class DecoderTest {
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
 static void rejects(float[][] raw,String label){
  try{YoloDecoder.decode(raw,2,.6f);throw new AssertionError("Did not reject "+label);}
  catch(IllegalArgumentException expected){}
 }
 public static void main(String[] args){
  float[][] raw={{50,51,150},{50,51,150},{20,20,20},{20,20,20},{.9f,.8f,.1f},{.1f,.2f,.85f}};
  var a=YoloDecoder.decode(raw,2,.6f);
  check(a.size()==2&&a.get(0).id==0&&a.get(1).id==1,"NMS/classes");
  float[][] t={{50,50,20,20,.9f,.1f},{51,51,20,20,.8f,.2f},{150,150,20,20,.1f,.85f}};
  check(YoloDecoder.decode(t,2,.6f).size()==2,"transposed");
  check(YoloDecoder.decode(new float[][]{{1,1,1,1,.1f,.2f}},2,.6f).isEmpty(),"confidence");
  check(YoloDecoder.decode(new float[][]{{1,1,2,2,.9f,.1f},{1,1,2,2,0,.8f}},2,.6f).size()==2,"class-aware NMS");
  check(YoloDecoder.decode(new float[][]{{Float.NaN,1,2,2,.9f,.1f},{1,1,0,2,.8f,.1f}},2,.6f).isEmpty(),"invalid boxes");
  rejects(new float[][]{},"empty");
  rejects(new float[][]{{1,1,1,1,.8f,.1f},{1,2}},"ragged");
  rejects(new float[6][6],"ambiguous square");
  System.out.println("Decoder: 8 tests passed");
 }
}
