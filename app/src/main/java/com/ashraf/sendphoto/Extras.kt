package com.ashraf.sendphoto

import kotlinx.coroutines.sync.Semaphore

/** 1.7: قفل بسيط على الـ Semaphore عشان تحديد عدد المصغرات اللي بتتحمّل مع بعض */
suspend fun <T> Semaphore.withLock(action: () -> T): T {
    acquire()
    return try {
        action()
    } finally {
        release()
    }
}
