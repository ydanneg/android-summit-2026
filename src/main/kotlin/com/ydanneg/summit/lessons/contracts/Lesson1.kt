package org.example.com.ydanneg.summit.lessons.contracts

fun process(input: String?) {
    if (input.isValid()) {
        println(input.length)
    }
}

fun String?.isValid(): Boolean {
    // if I return `true` then `this != null`
    return !this.isNullOrEmpty()
}
