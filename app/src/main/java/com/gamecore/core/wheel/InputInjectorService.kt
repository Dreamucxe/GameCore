package com.gamecore.core.wheel

import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent

/**
 * The privileged half of the High Sensitivity Wheel.
 *
 * Shizuku starts this class with `app_process` under shell uid 2000, in a process that has no Activity,
 * no Hilt graph and no GameCore singletons. It therefore does exactly one thing: turn the primitive
 * calls in [IInputInjector] into `MotionEvent`s and hand them to `InputManager.injectInputEvent`.
 *
 * **Why reflection.** `InputManager.injectInputEvent` is a hidden platform API. Shell uid holds
 * `android.permission.INJECT_EVENTS`, so the call is permitted, but the method is not part of the public
 * SDK and the class that owns it moved in Android 14 (`InputManager` → `InputManagerGlobal`). The
 * resolver below tries the documented-by-AOSP shapes in order, remembers the first that works and
 * reports every failure in [diagnostics]. If none resolves, [isReady] is false and the app says so —
 * it does not pretend a decorative wheel is injecting.
 *
 * **What success means.** `injectInputEvent` returning true means the input dispatcher accepted the
 * event. It does not mean a particular game consumed it, that the game's anti-cheat allowed it, or that
 * the event was merged with a physical finger the way the user expects. Those are device facts and the
 * diagnostics screen states them as unverified.
 */
class InputInjectorService : IInputInjector.Stub() {

    private val lock = Any()

    private var resolved: Injector? = null
    private var resolutionError: String? = null

    /** -1 means "no target"; the dispatcher's own `INJECT_TARGET_UID_ALL` value. */
    private var targetUid: Int = NO_TARGET

    /** The optional `injectInputEventToTarget` path, resolved lazily and at most once. */
    private var targeted: TargetedInjector? = null

    private var targetedChecked = false
    private var targetedError: String? = null

    private var active = false
    private var activePointerId = -1
    private var lastX = 0f
    private var lastY = 0f
    private var lastDownTime = 0L

    /**
     * True while the open stream is a multi-pointer [injectFrame] stream.
     *
     * The wheel's single-pointer calls and Actions' frames share one stream slot on purpose: the input
     * dispatcher has no notion of two independent gestures, so two DOWNs from two callers would be one
     * malformed stream. Whichever caller starts first owns the slot; the other's start cancels it.
     */
    private var frameMode = false
    private val frameIds = ArrayList<Int>(MAX_FRAME_POINTERS)
    private val frameXs = ArrayList<Float>(MAX_FRAME_POINTERS)
    private val frameYs = ArrayList<Float>(MAX_FRAME_POINTERS)
    private var frameDownTime = 0L

    private var accepted = 0L
    private var rejected = 0L
    private var lastError: String? = null

    init {
        synchronized(lock) { resolveLocked() }
    }

    override fun down(pointerId: Int, x: Float, y: Float, downTime: Long, eventTime: Long): Boolean =
        synchronized(lock) {
            if (pointerId !in WheelTouchProcessor.POINTER_ID_RANGE) {
                lastError = "Pointer id $pointerId is outside Android's 0..31 range."
                rejected++
                return@synchronized false
            }
            // A second DOWN without an UP is a lifecycle bug above us. Release the old stream rather than
            // stacking two pointers the game would have to disentangle.
            if (active) cancelLocked(lastDownTime, eventTime)
            val safeDown = if (downTime > 0L) downTime else eventTime
            val safeTime = eventTime.coerceAtLeast(safeDown)
            val sent = injectLocked(MotionEvent.ACTION_DOWN, pointerId, x, y, safeDown, safeTime)
            if (sent) {
                active = true
                frameMode = false
                activePointerId = pointerId
                lastX = x
                lastY = y
                lastDownTime = safeDown
            }
            sent
        }

    /**
     * Sends one complete multi-pointer frame.
     *
     * Validation is deliberately strict and local. The planner is the only caller, so a rejected frame
     * means the planner and the service disagree about what is down; injecting it anyway could leave a
     * finger pressed in the game after playback stops. Every rejection names the reason in [diagnostics].
     */
    override fun injectFrame(
        pointerIds: IntArray?,
        xs: FloatArray?,
        ys: FloatArray?,
        action: Int,
        changedIndex: Int,
        downTime: Long,
        eventTime: Long,
    ): Boolean = synchronized(lock) {
        if (pointerIds == null || xs == null || ys == null) {
            return@synchronized reject("injectFrame received a null array.")
        }
        val count = pointerIds.size
        if (count != xs.size || count != ys.size) {
            return@synchronized reject("injectFrame arrays differ in length.")
        }
        if (count < 1 || count > MAX_FRAME_POINTERS) {
            return@synchronized reject("injectFrame pointer count $count is outside 1..$MAX_FRAME_POINTERS.")
        }
        val seen = HashSet<Int>(count)
        for (index in 0 until count) {
            val id = pointerIds[index]
            if (id !in WheelTouchProcessor.POINTER_ID_RANGE) {
                return@synchronized reject("Pointer id $id is outside Android's 0..31 range.")
            }
            if (!seen.add(id)) {
                return@synchronized reject("Pointer id $id appears twice in one frame.")
            }
            if (!xs[index].isFinite() || !ys[index].isFinite()) {
                return@synchronized reject("injectFrame received a non-finite coordinate.")
            }
        }

        val safeTime = eventTime.coerceAtLeast(0L)
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                if (count != 1) {
                    return@synchronized reject("ACTION_DOWN must carry exactly one pointer, not $count.")
                }
                if (active) cancelLocked(lastDownTime, safeTime)
                val safeDown = if (downTime > 0L) downTime else safeTime
                val sent = injectFrameLocked(
                    pointerIds, xs, ys, MotionEvent.ACTION_DOWN, 0, safeDown,
                    safeTime.coerceAtLeast(safeDown),
                )
                if (sent) {
                    frameDownTime = safeDown
                    frameIds.clear()
                    frameIds += pointerIds[0]
                    frameXs.clear()
                    frameXs += xs[0]
                    frameYs.clear()
                    frameYs += ys[0]
                    active = true
                    frameMode = true
                    lastDownTime = safeDown
                }
                return@synchronized sent
            }

            MotionEvent.ACTION_MOVE,
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_POINTER_UP,
            -> Unit

            else -> return@synchronized reject("Unsupported MotionEvent action $action for injectFrame.")
        }

        if (!active || !frameMode) {
            return@synchronized reject("injectFrame ${actionName(action)} arrived with no frame stream open.")
        }
        val expected = when (action) {
            MotionEvent.ACTION_POINTER_DOWN -> frameIds.size + 1
            MotionEvent.ACTION_UP -> 1
            else -> frameIds.size
        }
        if (count != expected) {
            return@synchronized reject(
                "injectFrame ${actionName(action)} carried $count pointers; the open stream expects $expected.",
            )
        }
        if (action == MotionEvent.ACTION_UP && frameIds.size != 1) {
            return@synchronized reject(
                "injectFrame ACTION_UP arrived with ${frameIds.size} pointers still down; " +
                    "use POINTER_UP until one remains.",
            )
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) {
            if (changedIndex !in 0 until count) {
                return@synchronized reject(
                    "injectFrame ${actionName(action)} changedIndex $changedIndex is outside 0 until $count.",
                )
            }
        }
        // The pointer set has to evolve the way Android's own streams do: MOVE, CANCEL and POINTER_UP
        // repeat the held order exactly; POINTER_DOWN keeps the held order and inserts one new id. A
        // caller that reorders or renames a held pointer would make the game see a different finger
        // move, so it is refused instead of trusted.
        val consistent = when (action) {
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP ->
                frameIds.size == count && frameIds.indices.all { frameIds[it] == pointerIds[it] }

            MotionEvent.ACTION_POINTER_DOWN -> {
                var held = 0
                var ok = true
                for (index in 0 until count) {
                    if (index == changedIndex) continue
                    if (held >= frameIds.size || frameIds[held] != pointerIds[index]) {
                        ok = false
                        break
                    }
                    held++
                }
                ok && held == frameIds.size && pointerIds[changedIndex] !in frameIds
            }

            MotionEvent.ACTION_UP -> frameIds.size == 1 && frameIds[0] == pointerIds[0]
            else -> true
        }
        if (!consistent) {
            return@synchronized reject(
                "injectFrame ${actionName(action)} does not match the pointers the stream is holding.",
            )
        }

        val encoded = if (
            action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP
        ) {
            action or (changedIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        } else {
            action
        }
        val sent = injectFrameLocked(
            pointerIds, xs, ys, encoded, changedIndex, frameDownTime,
            safeTime.coerceAtLeast(frameDownTime),
        )
        if (!sent) return@synchronized false

        when (action) {
            MotionEvent.ACTION_MOVE -> {
                frameXs.clear()
                frameXs += xs.toList()
                frameYs.clear()
                frameYs += ys.toList()
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                frameIds.clear()
                frameIds += pointerIds.toList()
                frameXs.clear()
                frameXs += xs.toList()
                frameYs.clear()
                frameYs += ys.toList()
            }

            MotionEvent.ACTION_POINTER_UP -> {
                frameIds.clear()
                for (index in pointerIds.indices) {
                    if (index != changedIndex) frameIds += pointerIds[index]
                }
                frameXs.clear()
                for (index in xs.indices) {
                    if (index != changedIndex) frameXs += xs[index]
                }
                frameYs.clear()
                for (index in ys.indices) {
                    if (index != changedIndex) frameYs += ys[index]
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                frameIds.clear()
                frameXs.clear()
                frameYs.clear()
                active = false
                frameMode = false
            }
        }
        true
    }

    override fun move(pointerId: Int, x: Float, y: Float, downTime: Long, eventTime: Long): Boolean =
        synchronized(lock) {
            if (!active || frameMode || pointerId != activePointerId) return@synchronized false
            val safeDown = if (downTime > 0L) downTime else lastDownTime
            val sent = injectLocked(
                MotionEvent.ACTION_MOVE,
                pointerId,
                x,
                y,
                safeDown,
                eventTime.coerceAtLeast(safeDown),
            )
            if (sent) {
                lastX = x
                lastY = y
            }
            sent
        }

    override fun up(pointerId: Int, x: Float, y: Float, downTime: Long, eventTime: Long): Boolean =
        synchronized(lock) {
            if (!active || frameMode || pointerId != activePointerId) return@synchronized false
            val safeDown = if (downTime > 0L) downTime else lastDownTime
            val sent = injectLocked(
                MotionEvent.ACTION_UP,
                pointerId,
                x,
                y,
                safeDown,
                eventTime.coerceAtLeast(safeDown),
            )
            // The stream is over whether or not the final event was accepted. Keeping `active` true would
            // make a later cancel try to cancel a pointer the dispatcher has already released.
            active = false
            activePointerId = -1
            if (sent) {
                lastX = x
                lastY = y
            }
            sent
        }

    override fun cancel(pointerId: Int, downTime: Long, eventTime: Long): Boolean =
        synchronized(lock) { cancelLocked(downTime, eventTime) }

    override fun releaseAll() {
        synchronized(lock) {
            if (active) {
                cancelLocked(lastDownTime, SystemClock.uptimeMillis())
            }
            active = false
            frameMode = false
            activePointerId = -1
            frameIds.clear()
            frameXs.clear()
            frameYs.clear()
        }
    }

    override fun isReady(): Boolean = synchronized(lock) {
        if (resolved == null) resolveLocked()
        resolved != null
    }

    override fun isTargeted(): Boolean = synchronized(lock) {
        targetUid != NO_TARGET && resolveTargetedLocked() != null
    }

    override fun setTargetUid(uid: Int) {
        synchronized(lock) {
            val safeUid = uid.takeIf { it >= 0 } ?: NO_TARGET
            if (safeUid == targetUid) return@synchronized
            // A stream must end under the uid that received its DOWN. Controller normally guarantees
            // this, but the privileged binder boundary defends itself too.
            if (active) cancelLocked(lastDownTime, SystemClock.uptimeMillis())
            targetUid = safeUid
        }
    }

    override fun diagnostics(): String = synchronized(lock) {
        val how = resolved?.description ?: "unresolved"
        buildString {
            append("injector=").append(how)
            append("; accepted=").append(accepted)
            append("; rejected=").append(rejected)
            append("; active=").append(active)
            append("; mode=").append(
                when {
                    !active -> "idle"
                    frameMode -> "frame(${frameIds.size})"
                    else -> "single"
                },
            )
            append("; targetUid=").append(if (targetUid == NO_TARGET) "none" else targetUid.toString())
            append("; targeted=").append(
                when {
                    targetUid == NO_TARGET -> "notRequested"
                    targeted != null -> targeted!!.description
                    targetedChecked -> "unavailable"
                    else -> "unresolved"
                },
            )
            lastError?.let { append("; lastError=").append(it) }
            resolutionError?.let { append("; resolveError=").append(it) }
            targetedError?.let { append("; targetError=").append(it) }
        }
    }

    /**
     * Releases everything and leaves. Delayed by a moment so the binder reply to [destroy] can leave the
     * process before `System.exit` tears it down; a caller that sees an exception here would otherwise
     * have no way to distinguish "process gone" from "the helper failed".
     */
    override fun destroy() {
        releaseAll()
        Thread {
            try {
                Thread.sleep(150L)
            } catch (ignored: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            System.exit(0)
        }.apply {
            name = "wheel-injector-exit"
            isDaemon = true
            start()
        }
    }

    private fun cancelLocked(downTime: Long, eventTime: Long): Boolean {
        if (!active) return false
        val safeDown = if (downTime > 0L) downTime else lastDownTime
        val safeTime = eventTime.coerceAtLeast(safeDown)
        val sent = if (frameMode) {
            if (frameIds.isEmpty()) {
                false
            } else {
                injectFrameLocked(
                    frameIds.toIntArray(),
                    frameXs.toFloatArray(),
                    frameYs.toFloatArray(),
                    MotionEvent.ACTION_CANCEL,
                    0,
                    safeDown,
                    safeTime,
                )
            }
        } else {
            val pointer = activePointerId
            if (pointer < 0) {
                false
            } else {
                injectLocked(
                    MotionEvent.ACTION_CANCEL,
                    pointer,
                    lastX,
                    lastY,
                    safeDown,
                    safeTime,
                )
            }
        }
        active = false
        frameMode = false
        activePointerId = -1
        frameIds.clear()
        frameXs.clear()
        frameYs.clear()
        return sent
    }

    private fun injectLocked(
        action: Int,
        pointerId: Int,
        x: Float,
        y: Float,
        downTime: Long,
        eventTime: Long,
    ): Boolean {
        if (resolved == null) resolveLocked()
        if (resolved == null) {
            rejected++
            return false
        }
        // A NaN or infinity reaching MotionEvent makes an event the dispatcher can reject or, worse, a
        // coordinate no one can reason about. The wheel's maths is guarded, but this is a binder boundary.
        if (!x.isFinite() || !y.isFinite()) {
            lastError = "Refused a non-finite coordinate."
            rejected++
            return false
        }
        val event = try {
            buildEvent(action, pointerId, x, y, downTime, eventTime)
        } catch (error: Throwable) {
            lastError = "MotionEvent construction failed: ${error.javaClass.simpleName}"
            rejected++
            return false
        }
        return injectEventLocked(event, action)
    }

    private fun injectFrameLocked(
        pointerIds: IntArray,
        xs: FloatArray,
        ys: FloatArray,
        action: Int,
        changedIndex: Int,
        downTime: Long,
        eventTime: Long,
    ): Boolean {
        if (resolved == null) resolveLocked()
        if (resolved == null) {
            rejected++
            return false
        }
        val event = try {
            buildFrameEvent(pointerIds, xs, ys, action, changedIndex, downTime, eventTime)
        } catch (error: Throwable) {
            lastError = "Multi-pointer MotionEvent construction failed: ${error.javaClass.simpleName}"
            rejected++
            return false
        }
        return injectEventLocked(event, action)
    }

    private fun injectEventLocked(event: MotionEvent, action: Int): Boolean {
        val injector = resolved ?: return false
        val masked = action and MotionEvent.ACTION_MASK
        val targetedNow = if (targetUid == NO_TARGET) null else resolveTargetedLocked()
        return try {
            val result = if (targetedNow != null) {
                targetedNow.inject(event, targetUid)
            } else {
                injector.inject(event)
            }
            if (result) {
                accepted++
            } else {
                rejected++
                lastError = if (targetedNow != null) {
                    "Targeted dispatcher refused the ${actionName(masked)} event for uid $targetUid."
                } else {
                    "InputDispatcher refused the ${actionName(masked)} event."
                }
            }
            result
        } catch (denied: SecurityException) {
            rejected++
            lastError = "INJECT_EVENTS denied — the helper is not running as shell uid."
            false
        } catch (error: Throwable) {
            rejected++
            lastError = "${error.javaClass.simpleName}: ${error.message.orEmpty().take(120)}"
            false
        } finally {
            // Safe by the API's ownership rules: `injectInputEvent` copies the event into the dispatcher
            // queue before returning in asynchronous mode. Recycle only after the call has returned, never
            // before and never while another thread could still hold it.
            runCatching { event.recycle() }
        }
    }

    private fun buildEvent(
        action: Int,
        pointerId: Int,
        x: Float,
        y: Float,
        downTime: Long,
        eventTime: Long,
    ): MotionEvent {
        val properties = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = pointerId
                toolType = MotionEvent.TOOL_TYPE_FINGER
            },
        )
        val coordinates = arrayOf(
            MotionEvent.PointerCoords().apply {
                this.x = x
                this.y = y
                pressure = 1f
                size = 1f
            },
        )
        return MotionEvent.obtain(
            downTime,
            eventTime.coerceAtLeast(downTime),
            action,
            1,
            properties,
            coordinates,
            0,
            0,
            1f,
            1f,
            WheelTouchProcessor.INJECTED_DEVICE_ID,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0,
        )
    }

    /**
     * Builds one frame from the caller's parallel arrays.
     *
     * The pointers keep the order the caller gave them; that order is the pointer index the encoded
     * pointer action refers to, and the caller's [changedIndex] is already in that same order. Pressure
     * is zeroed for the finger that is leaving in an UP or POINTER_UP frame, which is what a real panel
     * reports and what some games read to distinguish a lift from a move.
     */
    private fun buildFrameEvent(
        pointerIds: IntArray,
        xs: FloatArray,
        ys: FloatArray,
        action: Int,
        changedIndex: Int,
        downTime: Long,
        eventTime: Long,
    ): MotionEvent {
        val count = pointerIds.size
        val properties = Array(count) { index ->
            MotionEvent.PointerProperties().apply {
                id = pointerIds[index]
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val masked = action and MotionEvent.ACTION_MASK
        val leaving = when (masked) {
            MotionEvent.ACTION_POINTER_UP -> changedIndex
            MotionEvent.ACTION_UP -> 0
            else -> -1
        }
        val coordinates = Array(count) { index ->
            MotionEvent.PointerCoords().apply {
                x = xs[index]
                y = ys[index]
                pressure = if (index == leaving) 0f else 1f
                size = 1f
            }
        }
        return MotionEvent.obtain(
            downTime,
            eventTime.coerceAtLeast(downTime),
            action,
            count,
            properties,
            coordinates,
            0,
            0,
            1f,
            1f,
            WheelTouchProcessor.INJECTED_DEVICE_ID,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0,
        )
    }

    private fun reject(reason: String): Boolean {
        lastError = reason
        rejected++
        return false
    }

    /**
     * Resolves a working injection call, the first time a method is needed.
     *
     * The ordering is newest-known-shape first. `InputManagerGlobal` was introduced with Android 14;
     * `InputManager.getInstance()` is the shape that works on 8–13. The `IInputManager` service path is
     * the fallback for a build where both façades were changed — it is the binder the façades themselves
     * call, so it is the most stable shape of the three, at the cost of one more reflection hop.
     */
    private fun resolveLocked() {
        if (resolved != null) return
        val failures = mutableListOf<String>()

        val facades = listOf(
            "android.hardware.input.InputManagerGlobal",
            "android.hardware.input.InputManager",
        )
        for (className in facades) {
            try {
                val type = Class.forName(className)
                val instance = staticInstance(type)
                if (instance == null) {
                    failures += "$className has no instance accessor"
                    continue
                }
                val method = type.declaredMethods.firstOrNull {
                    it.name == "injectInputEvent" &&
                        it.parameterTypes.size == 2 &&
                        InputEvent::class.java.isAssignableFrom(it.parameterTypes[0]) &&
                        it.parameterTypes[1] == Int::class.javaPrimitiveType
                }
                if (method == null) {
                    failures += "$className has no injectInputEvent(InputEvent, int)"
                    continue
                }
                method.isAccessible = true
                resolved = Injector(
                    description = className.substringAfterLast('.'),
                    call = { event -> (method.invoke(instance, event, ASYNC_MODE) as? Boolean) == true },
                )
                return
            } catch (error: Throwable) {
                failures += "$className: ${error.javaClass.simpleName}"
            }
        }

        // Direct IInputManager binder. This is the interface both façades proxy to.
        try {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val getService = serviceManager.getDeclaredMethod("getService", String::class.java)
                .apply { isAccessible = true }
            val binder = getService.invoke(null, "input") as? IBinder
            if (binder != null) {
                val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
                val asInterface = stub.getDeclaredMethod("asInterface", IBinder::class.java)
                    .apply { isAccessible = true }
                val service = asInterface.invoke(null, binder)
                val contract = Class.forName("android.hardware.input.IInputManager")
                val method = contract.getMethod(
                    "injectInputEvent",
                    InputEvent::class.java,
                    Int::class.javaPrimitiveType,
                ).apply { isAccessible = true }
                resolved = Injector(
                    description = "IInputManager binder",
                    call = { event -> (method.invoke(service, event, ASYNC_MODE) as? Boolean) == true },
                )
                return
            }
            failures += "ServiceManager returned no input binder"
        } catch (error: Throwable) {
            failures += "IInputManager: ${error.javaClass.simpleName}"
        }

        resolutionError = failures.joinToString(" | ").take(500)
    }

    /** `getInstance` on the two façades, public on some versions and declared on others. */
    private fun staticInstance(type: Class<*>): Any? {
        val method = type.declaredMethods.firstOrNull {
            it.name == "getInstance" &&
                java.lang.reflect.Modifier.isStatic(it.modifiers) &&
                it.parameterCount == 0
        } ?: return null
        method.isAccessible = true
        return method.invoke(null)
    }

    /**
     * Resolves `injectInputEventToTarget(InputEvent, int, int)`, the API 33+ form that makes the input
     * dispatcher verify the topmost touchable window belongs to [targetUid].
     *
     * Deliberately independent of the untargeted path: a build can expose one without the other, and when
     * this is absent the caller falls back to plain `injectInputEvent` rather than losing injection
     * entirely. The one-time scan is cached — a per-event reflection walk on the touch path would be a
     * latency cost the wheel exists to avoid.
     */
    private fun resolveTargetedLocked(): TargetedInjector? {
        if (targetedChecked) return targeted
        targetedChecked = true
        if (targetUid == NO_TARGET) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            targetedError = "injectInputEventToTarget requires Android 13 or newer"
            return null
        }
        val failures = mutableListOf<String>()

        val facades = listOf(
            "android.hardware.input.InputManagerGlobal",
            "android.hardware.input.InputManager",
        )
        for (className in facades) {
            try {
                val type = Class.forName(className)
                val instance = staticInstance(type)
                if (instance == null) {
                    failures += "$className has no instance accessor"
                    continue
                }
                val method = targetMethod(type)
                if (method == null) {
                    failures += "$className has no injectInputEventToTarget(InputEvent, int, int)"
                    continue
                }
                method.isAccessible = true
                targeted = TargetedInjector(
                    description = "${className.substringAfterLast('.')}.injectInputEventToTarget",
                    call = { event, uid ->
                        (method.invoke(instance, event, ASYNC_MODE, uid) as? Boolean) == true
                    },
                )
                return targeted
            } catch (error: Throwable) {
                failures += "$className: ${error.javaClass.simpleName}"
            }
        }

        try {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val getService = serviceManager.getDeclaredMethod("getService", String::class.java)
                .apply { isAccessible = true }
            val binder = getService.invoke(null, "input") as? IBinder
            if (binder == null) {
                failures += "ServiceManager returned no input binder"
            } else {
                val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
                val asInterface = stub.getDeclaredMethod("asInterface", IBinder::class.java)
                    .apply { isAccessible = true }
                val service = asInterface.invoke(null, binder)
                val contract = Class.forName("android.hardware.input.IInputManager")
                val method = targetMethod(contract)
                if (method == null) {
                    failures += "IInputManager has no injectInputEventToTarget(InputEvent, int, int)"
                } else {
                    method.isAccessible = true
                    targeted = TargetedInjector(
                        description = "IInputManager.injectInputEventToTarget",
                        call = { event, uid ->
                            (method.invoke(service, event, ASYNC_MODE, uid) as? Boolean) == true
                        },
                    )
                    return targeted
                }
            }
        } catch (error: Throwable) {
            failures += "IInputManager: ${error.javaClass.simpleName}"
        }

        targetedError = failures.joinToString(" | ").take(500)
        return null
    }

    private fun targetMethod(type: Class<*>): java.lang.reflect.Method? {
        val candidates: List<java.lang.reflect.Method> =
            type.declaredMethods.toList() + type.methods.toList()
        return candidates.firstOrNull {
            it.name == "injectInputEventToTarget" &&
                it.parameterCount == 3 &&
                InputEvent::class.java.isAssignableFrom(it.parameterTypes[0]) &&
                it.parameterTypes[1] == Int::class.javaPrimitiveType &&
                it.parameterTypes[2] == Int::class.javaPrimitiveType
        }
    }

    private fun actionName(action: Int): String = when (action) {
        MotionEvent.ACTION_DOWN -> "DOWN"
        MotionEvent.ACTION_MOVE -> "MOVE"
        MotionEvent.ACTION_UP -> "UP"
        MotionEvent.ACTION_CANCEL -> "CANCEL"
        else -> action.toString()
    }

    private class Injector(
        val description: String,
        val call: (InputEvent) -> Boolean,
    ) {
        fun inject(event: InputEvent): Boolean = call(event)
    }

    private class TargetedInjector(
        val description: String,
        val call: (InputEvent, Int) -> Boolean,
    ) {
        fun inject(event: InputEvent, uid: Int): Boolean = call(event, uid)
    }

    private companion object {
        /** `InputManager.INJECT_INPUT_EVENT_MODE_ASYNC`. */
        const val ASYNC_MODE = 0

        /**
         * The most pointers one frame may carry.
         *
         * Ten is Android's documented ceiling for simultaneous touch points on a touchscreen and the
         * same ceiling Actions' ten trigger slots use. The binder contract refuses more rather than
         * letting `MotionEvent` throw on a device with a lower limit.
         */
        const val MAX_FRAME_POINTERS = 10

        /** The dispatcher's "no target uid" value, also `UserHandle.USER_ALL`. */
        const val NO_TARGET = -1
    }
}
