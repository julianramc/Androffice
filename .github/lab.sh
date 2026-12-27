# What the model library and the models have (temporary)
set -x
mkdir -p /tmp/lab && cd /tmp/lab
V=0.10.35
curl -sL https://dl.google.com/dl/android/maven2/com/google/mediapipe/tasks-genai/maven-metadata.xml | grep -E "release|latest|0\.10\.(3|4)|1\." | tail -20
curl -sLO https://dl.google.com/dl/android/maven2/com/google/mediapipe/tasks-genai/$V/tasks-genai-$V.aar
unzip -q -o tasks-genai-$V.aar -d aar; cat aar/AndroidManifest.xml; ls -la aar aar/jni/*
cd aar; unzip -q -o classes.jar -d classes; cd classes; find . -path "*genai*" -name "*.class" | grep -v '\$\$\|AutoValue' | head -60
P=com.google.mediapipe.tasks.genai.llminference
javap -p -cp . $P.LlmInference '$P.LlmInference$LlmInferenceOptions' "$P.LlmInference\$LlmInferenceOptions\$Builder" "$P.LlmInference\$Backend" $P.LlmInferenceSession "$P.LlmInferenceSession\$LlmInferenceSessionOptions\$Builder" $P.LlmTaskRunner $P.PromptTemplates 2>/dev/null
javap -p -c -cp . $P.LlmInference | grep -A60 "createFromOptions\|LlmInference(android" | grep -i "invoke\|ldc" | head -60
cd ..
S=jni/x86_64/libllm_inference_engine_jni.so
strings -n 6 $S > /tmp/lab/s.txt; wc -l /tmp/lab/s.txt
grep -i "litertlm\|\.task\b\|LITERTLM" /tmp/lab/s.txt | head -30
grep -i "max.*tokens\|cache size\|kv.cache" /tmp/lab/s.txt | head -40
grep -i "opencl\|libOpenCL\|vndk\|webgpu\|vulkan" /tmp/lab/s.txt | head -40
grep -i "gpu" /tmp/lab/s.txt | grep -v "^_Z" | head -60
grep -i "xnnpack_cache\|weight_cache\|_cache\b\|program_cache\|mldrift" /tmp/lab/s.txt | head -30
grep -i "out of memory\|bad_alloc\|RESOURCE_EXHAUSTED\|failed to allocate\|mmap" /tmp/lab/s.txt | head -30
cd /tmp/lab
for f in Qwen2.5-0.5B-Instruct/resolve/49bfd323c25c9dae2118906e1f3ffd16e0729b13/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task Qwen2.5-1.5B-Instruct/resolve/60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task; do
  curl -sL -o m.task https://huggingface.co/litert-community/$f; ls -la m.task; xxd m.task | head -3
  python3 -c "
import zipfile
z=zipfile.ZipFile('m.task')
for i in z.infolist(): print(i.filename,i.file_size,i.compress_type,i.header_offset)
print(z.read('METADATA'))
"
  strings -n 4 m.task | head -200 | grep -i "ekv\|cache\|seq" | head
  rm m.task
done
for r in Qwen2.5-0.5B-Instruct Qwen2.5-1.5B-Instruct Gemma3-1B-IT gemma-3-270m-it SmolLM-135M-Instruct; do echo "== $r"; curl -sL https://huggingface.co/api/models/litert-community/$r | python3 -c "
import json,sys
d=json.load(sys.stdin); print(d.get('gated'), d.get('sha'), d.get('cardData',{}).get('license')); print([s['rfilename'] for s in d.get('siblings',[])])"; done
curl -sL "https://huggingface.co/api/models?author=litert-community&limit=200" | python3 -c "
import json,sys
for d in json.load(sys.stdin): print(d['id'], d.get('gated'), [t for t in d.get('tags',[]) if 'license' in t])"
