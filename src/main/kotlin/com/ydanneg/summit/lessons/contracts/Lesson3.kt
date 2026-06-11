package org.example.com.ydanneg.summit.lessons.contracts

import kotlin.contracts.contract

sealed class Result {
    data class Success(val data: String) : Result()
    data class Failure(val error: String) : Result()
}

fun Result.isSuccess(): Boolean {
    // if I return `true` then `this is Success`
    return this is Result.Success
}

fun handleResult(result: Result){
    if (result.isSuccess()) {
        println("Success: ${(result as Result.Success).data}")
    } else {
        println("Failure: ${(result as Result.Failure).error}")
    }

}