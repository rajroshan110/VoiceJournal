#include <jni.h>
#include <string>
#include <vector>
#include <cstring>
#include <chrono>
#include <mutex>
#include <new>
#include <exception>
#include <android/log.h>
#include "ggml-backend.h"
#include "whisper.h"

#define LOG_TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Safe conversion from standard UTF-8 C++ string to Java String (handles 4-byte UTF-8, emojis, and invalid sequences without JNI abort)
static jstring createJavaStringFromUtf8(JNIEnv *env, const char *bytes, size_t len) {
    if (env == nullptr) return nullptr;
    if (bytes == nullptr || len == 0) {
        return env->NewStringUTF("");
    }

    jbyteArray byteArray = env->NewByteArray(static_cast<jsize>(len));
    if (byteArray == nullptr) {
        LOGE("createJavaStringFromUtf8: Failed to allocate jbyteArray (len=%zu)", len);
        return nullptr;
    }

    env->SetByteArrayRegion(byteArray, 0, static_cast<jsize>(len), reinterpret_cast<const jbyte *>(bytes));
    if (env->ExceptionCheck()) {
        LOGE("createJavaStringFromUtf8: Exception in SetByteArrayRegion");
        env->ExceptionClear();
        env->DeleteLocalRef(byteArray);
        return nullptr;
    }

    jclass stringClass = env->FindClass("java/lang/String");
    if (stringClass == nullptr) {
        LOGE("createJavaStringFromUtf8: Failed to find java/lang/String");
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(byteArray);
        return nullptr;
    }

    jmethodID stringConstructor = env->GetMethodID(stringClass, "<init>", "([BLjava/lang/String;)V");
    if (stringConstructor == nullptr) {
        LOGE("createJavaStringFromUtf8: Failed to find String([BLjava/lang/String;)V constructor");
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(stringClass);
        env->DeleteLocalRef(byteArray);
        return nullptr;
    }

    jstring charsetName = env->NewStringUTF("UTF-8");
    if (charsetName == nullptr) {
        LOGE("createJavaStringFromUtf8: Failed to create charsetName string");
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(stringClass);
        env->DeleteLocalRef(byteArray);
        return nullptr;
    }

    jstring resultString = static_cast<jstring>(
        env->NewObject(stringClass, stringConstructor, byteArray, charsetName)
    );
    if (env->ExceptionCheck()) {
        LOGE("createJavaStringFromUtf8: Exception during String construction");
        env->ExceptionClear();
        resultString = nullptr;
    }

    env->DeleteLocalRef(charsetName);
    env->DeleteLocalRef(byteArray);
    env->DeleteLocalRef(stringClass);

    return resultString;
}

static jstring createJavaStringFromUtf8(JNIEnv *env, const std::string &str) {
    return createJavaStringFromUtf8(env, str.data(), str.length());
}

static std::once_flag g_backend_init_once;

static void whisperJniLogCallback(enum ggml_log_level level, const char * text, void * /*user_data*/) {
    if (text == nullptr) return;
    int prio = ANDROID_LOG_INFO;
    if (level == GGML_LOG_LEVEL_ERROR) {
        prio = ANDROID_LOG_ERROR;
    } else if (level == GGML_LOG_LEVEL_WARN) {
        prio = ANDROID_LOG_WARN;
    } else if (level == GGML_LOG_LEVEL_DEBUG) {
        prio = ANDROID_LOG_DEBUG;
    }
    __android_log_print(prio, LOG_TAG, "%s", text);
}

struct CallbackData {
    JNIEnv *env;
    jobject callback_obj;
    jmethodID method_id;
};

extern "C"
JNIEXPORT jlong JNICALL
Java_dev_voicejournal_transcription_WhisperLib_initContext(
    JNIEnv *env,
    jobject thiz,
    jstring model_path,
    jstring native_lib_dir) {
    if (model_path == nullptr) {
        LOGE("initContext failed: model_path is null");
        return 0;
    }

    auto start_time = std::chrono::high_resolution_clock::now();

    std::string lib_dir_str;
    if (native_lib_dir != nullptr) {
        const char *dir_chars = env->GetStringUTFChars(native_lib_dir, nullptr);
        if (dir_chars != nullptr) {
            lib_dir_str = dir_chars;
            env->ReleaseStringUTFChars(native_lib_dir, dir_chars);
        }
    }

    std::call_once(g_backend_init_once, [&lib_dir_str]() {
        whisper_log_set(whisperJniLogCallback, nullptr);
        if (!lib_dir_str.empty()) {
            LOGI("Loading ggml backends from: %s", lib_dir_str.c_str());
            ggml_backend_load_all_from_path(lib_dir_str.c_str());
        } else {
            LOGI("Loading ggml backends from default search path");
            ggml_backend_load_all();
        }
    });

    ggml_backend_dev_t cpu_dev = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_CPU);
    if (cpu_dev == nullptr) {
        static std::mutex g_backend_fallback_mutex;
        std::lock_guard<std::mutex> lock(g_backend_fallback_mutex);
        cpu_dev = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_CPU);
        if (cpu_dev == nullptr) {
            LOGE("No CPU backend found after ggml_backend_load_all; attempting direct soname fallback");
            static const char *kCpuBackendSonames[] = {
                "libggml-cpu-android_armv8.6_1.so",
                "libggml-cpu-android_armv8.2_2.so",
                "libggml-cpu-android_armv8.2_1.so",
                "libggml-cpu-android_armv8.0_1.so",
                "libggml-cpu.so",
            };
            for (const char *soname : kCpuBackendSonames) {
                if (ggml_backend_load(soname) != nullptr) {
                    cpu_dev = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_CPU);
                    if (cpu_dev != nullptr) {
                        LOGI("Loaded fallback CPU backend via soname: %s", soname);
                        break;
                    }
                }
            }
        }
    }

    if (cpu_dev == nullptr) {
        LOGE("initContext failed: no GGML CPU backend device available; aborting init to avoid SIGABRT");
        return 0;
    }

    const char *cpu_desc = ggml_backend_dev_description(cpu_dev);
    LOGI("GGML CPU backend loaded: %s", cpu_desc != nullptr ? cpu_desc : "unknown");

    const char *path = env->GetStringUTFChars(model_path, nullptr);
    if (path == nullptr) {
        LOGE("initContext failed: GetStringUTFChars returned nullptr");
        return 0;
    }

    LOGI("=== JNI initContext Called (whisper.cpp %s) ===", whisper_version());
    LOGI("Model Path: %s", path);

#ifdef __OPTIMIZE__
    LOGI("Build Verification: C++ Compiler Optimization = ENABLED (__OPTIMIZE__)");
#else
    LOGI("Build Verification: C++ Compiler Optimization = DISABLED (DEBUG UNOPTIMIZED!)");
#endif

#ifdef __ARM_NEON
    LOGI("Build Verification: ARM NEON Acceleration = ENABLED (__ARM_NEON)");
#else
    LOGI("Build Verification: ARM NEON Acceleration = DISABLED");
#endif

#ifdef __ARM_FEATURE_FP16_VECTOR_ARITHMETIC
    LOGI("Build Verification: ARM FP16 Vector Arithmetic = ENABLED");
#else
    LOGI("Build Verification: ARM FP16 Vector Arithmetic = DISABLED");
#endif

#ifdef __ARM_FEATURE_DOTPROD
    LOGI("Build Verification: ARM Dot Product SIMD = ENABLED");
#else
    LOGI("Build Verification: ARM Dot Product SIMD = DISABLED");
#endif

    LOGI("Whisper System Info: %s", whisper_print_system_info());

    whisper_context_params cparams = whisper_context_default_params();
    struct whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);

    std::string path_str(path);
    env->ReleaseStringUTFChars(model_path, path);

    auto end_time = std::chrono::high_resolution_clock::now();
    auto duration_ms = std::chrono::duration_cast<std::chrono::milliseconds>(end_time - start_time).count();

    if (ctx == nullptr) {
        LOGE("Failed to initialize whisper_context from file: %s (Time: %lld ms)", path_str.c_str(), (long long)duration_ms);
    } else {
        LOGI("Successfully initialized whisper_context ptr: %p (Load Time: %lld ms)", ctx, (long long)duration_ms);
    }

    return reinterpret_cast<jlong>(ctx);
}

extern "C"
JNIEXPORT jstring JNICALL
Java_dev_voicejournal_transcription_WhisperLib_fullTranscribe(
    JNIEnv *env,
    jobject thiz,
    jlong context_ptr,
    jfloatArray audio_samples,
    jint num_threads,
    jstring language,
    jstring initial_prompt,
    jstring vad_model_path,
    jobject callback) {

    struct whisper_context *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    if (ctx == nullptr) {
        LOGE("fullTranscribe failed: context_ptr is null!");
        return createJavaStringFromUtf8(env, "Error: Whisper context is null");
    }

    if (audio_samples == nullptr) {
        LOGE("fullTranscribe failed: audio_samples is null!");
        return createJavaStringFromUtf8(env, "Error: Audio samples array is null");
    }

    std::string req_lang = "auto";
    if (language != nullptr) {
        const char *lang_str = env->GetStringUTFChars(language, nullptr);
        if (lang_str != nullptr) {
            if (std::strlen(lang_str) > 0) {
                req_lang = lang_str;
            }
            env->ReleaseStringUTFChars(language, lang_str);
        }
    }

    std::string prompt_str;
    if (initial_prompt != nullptr) {
        const char *p_str = env->GetStringUTFChars(initial_prompt, nullptr);
        if (p_str != nullptr) {
            prompt_str = p_str;
            env->ReleaseStringUTFChars(initial_prompt, p_str);
        }
    }

    std::string vad_str;
    if (vad_model_path != nullptr) {
        const char *v_str = env->GetStringUTFChars(vad_model_path, nullptr);
        if (v_str != nullptr) {
            vad_str = v_str;
            env->ReleaseStringUTFChars(vad_model_path, v_str);
        }
    }

    jsize num_samples = env->GetArrayLength(audio_samples);
    if (num_samples <= 0) {
        LOGE("fullTranscribe failed: audio_samples array is empty!");
        return createJavaStringFromUtf8(env, "");
    }

    jfloat *samples = env->GetFloatArrayElements(audio_samples, nullptr);
    if (samples == nullptr) {
        LOGE("fullTranscribe failed: GetFloatArrayElements returned nullptr (Native allocation failure / Out of memory)");
        return createJavaStringFromUtf8(env, "Error: Native audio buffer allocation failed (Out of memory)");
    }

    LOGI("=== JNI fullTranscribe Execution Start ===");
    LOGI("Audio Samples: %d (%.2f seconds of 16kHz audio)", num_samples, (double)num_samples / 16000.0);
    LOGI("Requested Threads: %d", num_threads);
    LOGI("Requested Language Setting: '%s'", req_lang.c_str());

    try {
        whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
        params.greedy.best_of = 1;
        params.print_progress = false;
        params.print_special = false;
        params.print_realtime = false;
        params.print_timestamps = false;
        params.translate = false;
        params.language = req_lang.c_str();
        params.n_threads = num_threads;
        params.no_context = true;
        params.n_max_text_ctx = 0;
        params.temperature = 0.0f;
        params.temperature_inc = 0.0f;
        params.entropy_thold = 2.4f;
        params.logprob_thold = -1.0f;
        params.suppress_blank = true;
        params.suppress_nst = true;

        if (!prompt_str.empty()) {
            params.initial_prompt = prompt_str.c_str();
        }
        if (!vad_str.empty()) {
            params.vad = true;
            params.vad_model_path = vad_str.c_str();
            params.vad_params = whisper_vad_default_params();
            LOGI("VAD enabled with model: %s", vad_str.c_str());
        }

        CallbackData cb_data;
        cb_data.env = env;
        cb_data.callback_obj = callback;
        cb_data.method_id = nullptr;

        if (callback != nullptr) {
            jclass callback_class = env->GetObjectClass(callback);
            if (callback_class != nullptr) {
                cb_data.method_id = env->GetMethodID(callback_class, "onNewSegment", "(Ljava/lang/String;)V");
                env->DeleteLocalRef(callback_class);
            }
            if (cb_data.method_id != nullptr) {
                params.new_segment_callback = [](struct whisper_context * ctx, struct whisper_state * state, int n_new, void * user_data) {
                    CallbackData *data = static_cast<CallbackData *>(user_data);
                    if (data && data->env && data->callback_obj && data->method_id) {
                        int n_segments = whisper_full_n_segments(ctx);
                        int start_idx = n_segments - n_new;
                        std::string new_text;
                        for (int i = start_idx; i < n_segments; ++i) {
                            const char *seg_text = whisper_full_get_segment_text(ctx, i);
                            if (seg_text != nullptr) {
                                new_text += seg_text;
                            }
                        }
                        if (!new_text.empty()) {
                            LOGI("Partial segment generated: n_new=%d, byte_len=%zu", n_new, new_text.length());
                            jstring jtext = createJavaStringFromUtf8(data->env, new_text);
                            if (jtext != nullptr) {
                                data->env->CallVoidMethod(data->callback_obj, data->method_id, jtext);
                                if (data->env->ExceptionCheck()) {
                                    LOGE("Exception in Java onNewSegment callback");
                                    data->env->ExceptionClear();
                                }
                                data->env->DeleteLocalRef(jtext);
                            }
                        }
                    }
                };
                params.new_segment_callback_user_data = &cb_data;
            }
        }

        auto infer_start = std::chrono::high_resolution_clock::now();
        int ret = whisper_full(ctx, params, samples, num_samples);
        auto infer_end = std::chrono::high_resolution_clock::now();
        auto infer_ms = std::chrono::duration_cast<std::chrono::milliseconds>(infer_end - infer_start).count();

        if (ret != 0) {
            LOGE("whisper_full FAILED with return code: %d (Inference Time: %lld ms)", ret, (long long)infer_ms);
            env->ReleaseFloatArrayElements(audio_samples, samples, JNI_ABORT);
            return createJavaStringFromUtf8(env, "Error: Native transcription failed");
        }

        int detected_lang_id = whisper_full_lang_id(ctx);
        const char *detected_lang_str = (detected_lang_id >= 0) ? whisper_lang_str(detected_lang_id) : nullptr;
        LOGI("whisper_full Completed Successfully in %lld ms (language='%s')",
             (long long)infer_ms,
             detected_lang_str ? detected_lang_str : "unknown");
        whisper_print_timings(ctx);

        std::string result_text;
        int n_segments = whisper_full_n_segments(ctx);
        for (int i = 0; i < n_segments; ++i) {
            const char *text = whisper_full_get_segment_text(ctx, i);
            if (text != nullptr) {
                result_text += text;
            }
        }

        LOGI("Transcription finished: %d segments, total_byte_len=%zu", n_segments, result_text.length());

        env->ReleaseFloatArrayElements(audio_samples, samples, JNI_ABORT);

        jstring final_result = createJavaStringFromUtf8(env, result_text);
        if (final_result == nullptr) {
            LOGE("Failed to create Java String from transcription result");
            return createJavaStringFromUtf8(env, "Error: Failed to convert transcription text to Java String");
        }
        return final_result;
    } catch (const std::bad_alloc &e) {
        LOGE("C++ std::bad_alloc during transcription: %s", e.what());
        env->ReleaseFloatArrayElements(audio_samples, samples, JNI_ABORT);
        return createJavaStringFromUtf8(env, "Error: Out of memory in Whisper native engine");
    } catch (const std::exception &e) {
        LOGE("C++ std::exception during transcription: %s", e.what());
        env->ReleaseFloatArrayElements(audio_samples, samples, JNI_ABORT);
        std::string err_msg = std::string("Error: Native engine exception: ") + e.what();
        return createJavaStringFromUtf8(env, err_msg);
    } catch (...) {
        LOGE("Unknown C++ exception during transcription");
        env->ReleaseFloatArrayElements(audio_samples, samples, JNI_ABORT);
        return createJavaStringFromUtf8(env, "Error: Unknown native transcription error");
    }
}

extern "C"
JNIEXPORT jstring JNICALL
Java_dev_voicejournal_transcription_WhisperLib_getLastDetectedLanguage(
    JNIEnv *env,
    jobject thiz,
    jlong context_ptr) {
    struct whisper_context *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    if (ctx == nullptr) {
        return createJavaStringFromUtf8(env, "unknown");
    }
    int lang_id = whisper_full_lang_id(ctx);
    const char *lang_str = (lang_id >= 0) ? whisper_lang_str(lang_id) : nullptr;
    if (lang_str == nullptr) {
        return createJavaStringFromUtf8(env, "unknown");
    }
    return createJavaStringFromUtf8(env, lang_str);
}

extern "C"
JNIEXPORT void JNICALL
Java_dev_voicejournal_transcription_WhisperLib_freeContext(JNIEnv *env, jobject thiz, jlong context_ptr) {
    struct whisper_context *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    if (ctx != nullptr) {
        LOGI("freeContext freeing ptr: %p", ctx);
        whisper_free(ctx);
    }
}
