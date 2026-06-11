# Kotlin Contracts

### Teaching the compiler to smart-cast for you

**Android Guild · Lunch & Learn · 15 min**

---

## What are contracts?

Kotlin contracts are a compiler hint mechanism — a way for a function to declare facts
about its behavior that the compiler can't infer from the body alone. The compiler then
uses those facts at the call site to enable smart-casts, prove `val` initialization, and
generally write less defensive code.

- **Main effect:** `returns(x) implies (cond)` — unlock smart-casts after your own
  predicate / guard functions.
- **Bonus effect:** `callsInPlace(block, kind)` — invocation guarantees for inline
  lambdas (the machinery behind `let` / `run` / `apply`). Covered briefly at the end.
- **Trust-based:** the compiler does not verify the body — you own correctness.
- **Limited conditions:** null checks, `is`/`!is`, booleans, `&& || !` only.

### When were they added?

- **Kotlin 1.3 (Oct 2018)** — contracts introduced as an experimental feature; stdlib
  functions like `require`, `requireNotNull`, `check`, `assert`, `run`, `let`, `apply`,
  `with`, `also` ship with contracts internally.
- **Still experimental for user code** as of Kotlin 2.x — declaring your own contracts
  needs `@OptIn(ExperimentalContracts::class)`. Stdlib use is stable.

### Opting in module-wide via compiler options

Skip per-file `@OptIn` by opting in once in your Gradle build:

```kotlin
// build.gradle.kts
kotlin {
    compilerOptions {
        optIn.add("kotlin.contracts.ExperimentalContracts")
    }
}
```

Equivalent raw compiler flag: `-opt-in=kotlin.contracts.ExperimentalContracts`.
Applies to every source file in the module — no annotation needed at the declaration site.

---

What you'll leave with:

- Why the compiler ignores your null checks
- `returns ... implies` for smart casting (the main tool)
- Three concrete patterns via [`Lesson1.kt`](src/main/kotlin/com/ydanneg/summit/lessons/contracts/Lesson1.kt), [`Lesson2.kt`](src/main/kotlin/com/ydanneg/summit/lessons/contracts/Lesson2.kt), [`Lesson3.kt`](src/main/kotlin/com/ydanneg/summit/lessons/contracts/Lesson3.kt)
- When to reach for them (and when not to)
- A quick taste of `callsInPlace` at the end

---

## 1. The problem — what contracts solve  ·  ~2:00

Three flavors of "you know it, the compiler doesn't" — one per Lesson.

### A. Predicate doesn't carry the null check (Lesson 1)

```kotlin
fun process(input: String?) {
    if (input.isValid()) {
        println(input.length)  // error: input is String?
    }
}

fun String?.isValid(): Boolean = !this.isNullOrEmpty()
```

Smart-cast stops at the function boundary. Compiler can't see through `isValid()`'s body —
so you fall back to `!!` or `?.` at every call site.

### B. Guard / require doesn't promote the smart-cast (Lesson 2)

```kotlin
fun requireUser(user: User?) {
    if (user == null) error("user required")
}

fun save(user: User?) {
    requireUser(user)
    user.commit()           // error: user is User?
}
```

`requireUser` throws on null — but the compiler still treats `user` as nullable after the
call. Stdlib `require` / `requireNotNull` works because *it* has a contract; yours doesn't.

### C. Named sealed-type predicate forces ugly casts (Lesson 3)

```kotlin
sealed class Result {
    data class Success(val data: String) : Result()
    data class Failure(val error: String) : Result()
}

fun Result.isSuccess(): Boolean = this is Result.Success

fun handleResult(result: Result) {
    if (result.isSuccess()) {
        println((result as Result.Success).data)   // manual cast required
    }
}
```

A raw `if (result is Result.Success)` smart-casts fine — but the named predicate breaks
the chain. You end up with `as` casts or duplicated `is` checks.

> **All three failures, one cause:** the compiler can't see through your function.
> **The fix:** a contract tells it what the return value *means* — and the smart-cast flows again.

---

## 2. The main effect — `returns(x) implies`  ·  ~1:00

| Form | Reads as | Unlocks |
|---|---|---|
| `returns(true) implies (cond)` | "If I return `true`, this condition holds." | Smart cast after a boolean predicate |
| `returns(false) implies (cond)` | "If I return `false`, this condition holds." | Smart cast on the negative branch |
| `returns() implies (cond)` | "If I return normally (don't throw), this condition holds." | Smart cast after a guard / require |
| `returnsNotNull() implies (cond)` | "If my result is non-null, this condition holds." | Smart cast on `?:` early-return / `let` |

That's the whole API of the part you'll use day to day. `callsInPlace` exists but is
for inline-function authors — covered at the end.

---

## 3. Anatomy of a contract function  ·  ~1:30

```kotlin
fun String?.isValid(): Boolean {
    contract {
        returns(true) implies (this@isValid != null)
    }
    return this != null && this.isNotEmpty()
}
```

- `contract { }` must be the **first statement**.
- Opt in: `@OptIn(ExperimentalContracts::class)` — or module-wide (see top).
- Conditions allow only: `== / != null`, `is / !is`, `true / false`, `&& || !`.
- Reference the receiver as `this@functionName`.

> **Rule of thumb:** if the condition isn't a null check, a type check, or a boolean — it can't go in a contract.

---

## 4. Lesson 1 — null smart-cast ([`Lesson1.kt`](src/main/kotlin/com/ydanneg/summit/lessons/contracts/Lesson1.kt))  ·  ~2:00

`returns(true) implies (… != null)` — predicate that doubles as a null check.

```kotlin
// Lesson1.kt — before
fun process(input: String?) {
    if (input.isValid()) {
        println(input.length)        // error: input is String?
    }
}

fun String?.isValid(): Boolean {
    // if I return `true` then `this != null`
    return !this.isNullOrEmpty()
}
```

Add the contract:

```kotlin
fun String?.isValid(): Boolean {
    contract { returns(true) implies (this@isValid != null) }
    return !this.isNullOrEmpty()
}
```

> **Result:** `input.length` compiles — `input` smart-casts to `String` inside the `if`.

- Exactly how stdlib `isNullOrEmpty`, `isNullOrBlank` work.

---

## 5. Lesson 2 — guard / require ([`Lesson2.kt`](src/main/kotlin/com/ydanneg/summit/lessons/contracts/Lesson2.kt))  ·  ~2:00

`returns() implies (…)` — a function that throws on bad input promotes the smart-cast
to **everything below the call**.

```kotlin
// Lesson2.kt — before
fun requireUser(user: User?) {
    // if I return (no throws) then `user != null`
    if (user == null) error("user required")
}

fun save(user: User?) {
    requireUser(user)
    user.commit()    // error: user is User?
}
```

Add the contract:

```kotlin
fun requireUser(user: User?) {
    contract { returns() implies (user != null) }
    if (user == null) error("user required")
}
```

- `returns()` with no argument = *function returns normally (no throw)*.
- Exactly how stdlib `require`, `requireNotNull`, `check`, `assert` work.
- Everything after the call sees `user` as `User`.

---

## 6. Lesson 3 — sealed-class type smart-cast ([`Lesson3.kt`](src/main/kotlin/com/ydanneg/summit/lessons/contracts/Lesson3.kt))  ·  ~2:00

`returns(true) implies (… is Subtype)` — named predicates over sealed hierarchies.

```kotlin
// Lesson3.kt — before
sealed class Result {
    data class Success(val data: String) : Result()
    data class Failure(val error: String) : Result()
}

fun Result.isSuccess(): Boolean {
    // if I return `true` then `this is Success`
    return this is Result.Success
}

fun handleResult(result: Result) {
    if (result.isSuccess()) {
        println("Success: ${(result as Result.Success).data}")   // ugly cast
    } else {
        println("Failure: ${(result as Result.Failure).error}")
    }
}
```

Add the contract:

```kotlin
fun Result.isSuccess(): Boolean {
    contract { returns(true) implies (this@isSuccess is Result.Success) }
    return this is Result.Success
}
```

Now the call site drops the cast — and the `else` branch smart-casts to `Failure`
automatically because the sealed hierarchy is exhausted:

```kotlin
fun handleResult(result: Result) {
    if (result.isSuccess()) {
        println("Success: ${result.data}")     // result: Success
    } else {
        println("Failure: ${result.error}")    // result: Failure
    }
}
```

> **Pattern:** every sealed result/state type benefits — name the predicate, contract it,
> let the call site read like prose.

---

## 7. When to use them — and when not  ·  ~1:00

**Reach for a contract**

- Reusable null / empty predicates you call a lot.
- Validation & guard helpers (`require` / `check` style).
- Named predicates over sealed result / state types (Lesson 3 pattern).
- Anywhere you keep writing `!!` or `as` after your own boolean.

**Skip it**

- The stdlib already covers it — don't reinvent `isNullOrEmpty`.
- One-off logic where a plain local null check reads clearer.
- When you can't actually guarantee the promise.
- Remember: still experimental for your own functions.

---

## 8. Five things that bite people  ·  ~1:15

1. **The compiler trusts you blindly.** A wrong contract = wrong smart-cast = runtime crash. You own correctness.
2. **It must be the first statement.** And the function needs a block body `{ }` — not an `=` expression body.
3. **Still opt-in.** `@OptIn(ExperimentalContracts::class)` per declaration, or opt in module-wide via Gradle: `kotlin { compilerOptions { optIn.add("kotlin.contracts.ExperimentalContracts") } }` (raw flag: `-opt-in=kotlin.contracts.ExperimentalContracts`). Stable for stdlib, experimental for yours.
4. **Conditions are limited.** Null checks, `is / !is`, booleans and `&& || !` only. No arbitrary expressions.
5. **Mind the receiver.** Inside `implies`, refer to an extension receiver as `this@functionName`.

---

## 10. Bonus — `callsInPlace` (optional)  ·  ~1:30

Skip if short on time. The other contract effect — for inline higher-order functions.
Tells the compiler how often a lambda runs, which unlocks `val` initialization inside
the lambda.

```kotlin
inline fun <T> measured(block: () -> T): T {
    contract { callsInPlace(block, EXACTLY_ONCE) }
    val start = System.nanoTime()
    return block().also { log(System.nanoTime() - start) }
}

fun load() {
    val data: Data              // declared, not assigned
    measured { data = fetch() } // assign a val in a lambda
    render(data)                // compiler knows it's set
}
```

`InvocationKind` values: `EXACTLY_ONCE`, `AT_MOST_ONCE`, `AT_LEAST_ONCE`, `UNKNOWN`.
Same machinery behind stdlib `let` / `run` / `apply` / `with` / `also`. Reach for it
when writing your own scope-function-style inline helpers.

---

## 11. Takeaways  ·  ~0:45

- **Fewer `!!` and `as` casts** — contracts let your own predicates and guards unlock smart-casts.
- **Three patterns** — Lesson 1 (null), Lesson 2 (guard / `returns()`), Lesson 3 (sealed type).
- **Stay honest** — the compiler trusts the contract, so make sure it's true.

### Questions?
