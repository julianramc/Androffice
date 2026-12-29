#pragma once

// What the engine's JNI bindings share: strings, and errors that Java can catch

#include "JavaStrings.h"

#include <android/log.h>
#include <jni.h>

#include <exception>
#include <string>

namespace eo
{
	inline std::wstring ToWide(JNIEnv* env, jstring value)
	{
		if (!value)
			return std::wstring();
		const jchar* chars = env->GetStringChars(value, nullptr);
		std::wstring result = WideFromUtf16(chars, env->GetStringLength(value));
		env->ReleaseStringChars(value, chars);
		return result;
	}

	inline std::string ToUtf8(JNIEnv* env, jstring value)
	{
		if (!value)
			return std::string();
		const jchar* chars = env->GetStringChars(value, nullptr);
		std::string result = Utf8FromUtf16(chars, env->GetStringLength(value));
		env->ReleaseStringChars(value, chars);
		return result;
	}

	// Of text of a file, which may not be UTF-8: NewStringUTF would end the app
	inline jstring ToJava(JNIEnv* env, const std::string& utf8)
	{
		const std::u16string text = Utf16FromUtf8(utf8);
		return env->NewString(reinterpret_cast<const jchar*>(text.data()), (jsize)text.size());
	}

	// Runs [action]. An exception of C++ would end the app where it leaves the binding: Java gets one of
	// its own instead, and [otherwise] is the result nobody reads
	template <typename Result, typename Action>
	Result Guarded(JNIEnv* env, Result otherwise, Action action)
	{
		std::string error;
		try
		{
			return action();
		}
		catch (const std::exception& e)
		{
			error = e.what();
		}
		catch (...)
		{
			error = "unknown";
		}
		__android_log_print(ANDROID_LOG_ERROR, "eoengine", "C++ exception: %s", error.c_str());
		if (!env->ExceptionCheck())
			env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), ("the engine: " + error).c_str());
		return otherwise;
	}
}
