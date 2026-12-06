package io.royaletracker.app;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.ZipFile;

/** Desktop-only test of the production shape validator and decoder using the synthetic fixture. */
public class OnnxFixtureTest {
    public static void main(String[] args) throws Exception {
        byte[] model;
        try (ZipFile zip = new ZipFile(args[0]); InputStream in = zip.getInputStream(zip.getEntry("model.onnx"))) {
            model = in.readAllBytes();
        }
        var env = OrtEnvironment.getEnvironment();
        try (var options = new OrtSession.SessionOptions(); var session = env.createSession(model, options)) {
            long[] input = LocalDetector.validate(session, 2);
            if (!Arrays.equals(input, new long[]{1, 3, 32, 32})) throw new AssertionError("Synthetic input shape");
            try (var tensor = OnnxTensor.createTensor(env, FloatBuffer.allocate(3072), input);
                 var result = session.run(Map.of(session.getInputNames().iterator().next(), tensor))) {
                var out = (float[][][])result.get(0).getValue();
                var hits = YoloDecoder.decode(out[0], 2, .60f);
                if (hits.size() != 2 || hits.get(0).id != 0 || hits.get(1).id != 1
                    || Math.abs(hits.get(0).score - .95f) > .0001f
                    || Math.abs(hits.get(1).score - .91f) > .0001f) throw new AssertionError("Synthetic boxes");
            }
        }
        System.out.println("ONNX fixture: production shape validator, CPU inference, decoder and class NMS passed");
    }
}
