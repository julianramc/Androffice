// JNI binding of the spell checker for libeditors (lib.editors.base.engine.NativeEngine)

#include "JniSupport.h"
#include "Speller.h"

#include <string>
#include <vector>

namespace
{
	eo::Speller* FromHandle(jlong handle)
	{
		return reinterpret_cast<eo::Speller*>(handle);
	}
}

extern "C"
{
	// 0 if the dictionary can't be read
	JNIEXPORT jlong JNICALL
	Java_lib_editors_base_engine_NativeEngine_nativeCreateSpeller(JNIEnv* env, jobject, jstring affPath, jstring dicPath)
	{
		auto* speller = new eo::Speller(eo::ToUtf8(env, affPath), eo::ToUtf8(env, dicPath));
		if (!speller->IsLoaded())
		{
			delete speller;
			return 0;
		}
		return reinterpret_cast<jlong>(speller);
	}

	JNIEXPORT void JNICALL
	Java_lib_editors_base_engine_NativeEngine_nativeDestroySpeller(JNIEnv*, jobject, jlong handle)
	{
		delete FromHandle(handle);
	}

	JNIEXPORT jbooleanArray JNICALL
	Java_lib_editors_base_engine_NativeEngine_nativeSpell(JNIEnv* env, jobject, jlong handle, jobjectArray words)
	{
		const jsize count = env->GetArrayLength(words);
		std::vector<jboolean> correct(count);
		for (jsize i = 0; i < count; ++i)
		{
			auto word = static_cast<jstring>(env->GetObjectArrayElement(words, i));
			correct[i] = FromHandle(handle)->Spell(eo::ToUtf8(env, word)) ? JNI_TRUE : JNI_FALSE;
			env->DeleteLocalRef(word);
		}
		jbooleanArray result = env->NewBooleanArray(count);
		env->SetBooleanArrayRegion(result, 0, count, correct.data());
		return result;
	}

	JNIEXPORT jobjectArray JNICALL
	Java_lib_editors_base_engine_NativeEngine_nativeSuggest(JNIEnv* env, jobject, jlong handle, jstring word)
	{
		const std::vector<std::string> suggestions = FromHandle(handle)->Suggest(eo::ToUtf8(env, word));
		jobjectArray result = env->NewObjectArray(static_cast<jsize>(suggestions.size()), env->FindClass("java/lang/String"), nullptr);
		for (size_t i = 0; i < suggestions.size(); ++i)
		{
			jstring suggestion = eo::ToJava(env, suggestions[i]);
			env->SetObjectArrayElement(result, static_cast<jsize>(i), suggestion);
			env->DeleteLocalRef(suggestion);
		}
		return result;
	}

	JNIEXPORT void JNICALL
	Java_lib_editors_base_engine_NativeEngine_nativeAddWord(JNIEnv* env, jobject, jlong handle, jstring word)
	{
		FromHandle(handle)->Add(eo::ToUtf8(env, word));
	}
}
