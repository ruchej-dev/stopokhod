package com.stopokhod.app.core.data.tracking

import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackingStateStoreTest {
    @Test
    fun `the store starts idle and publishes updates`() {
        val store = TrackingStateStore()

        assertEquals(TrackingState.Idle, store.state.value)

        store.set(TrackingState.Running(StepSourceType.STEP_COUNTER))
        assertEquals(TrackingState.Running(StepSourceType.STEP_COUNTER), store.state.value)

        store.set(TrackingState.Stopped)
        assertEquals(TrackingState.Stopped, store.state.value)
    }
}
