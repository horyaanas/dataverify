package com.anas.datmatcher.core.util

sealed interface Resource<out T> {
    data class Success<out T>(val data: T) : Resource<T>
    data class Error(val message: String, val cause: Throwable? = null) : Resource<Nothing>
    data class Loading(val progress: Float = 0f, val message: String? = null) : Resource<Nothing>
}

