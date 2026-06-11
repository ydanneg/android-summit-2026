package org.example.com.ydanneg.summit.lessons.contracts

class User {
    fun commit() {}
}

fun requireUser(user: User?) {
    // if I return (no throws) then `user != null`
    if (user == null) error("user required")
}

fun save(user: User?) {
    requireUser(user)
    user.commit()
}