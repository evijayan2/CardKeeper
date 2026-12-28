package com.impactflowlabs.cardkeeper.ui.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class EphemeralPasswordTest {

    @Test
    fun `take returns stored password once and clears it`() {
        val holder = EphemeralPassword()
        holder.store("secret-1")

        assertThat(holder.take()).isEqualTo("secret-1")
        assertThat(holder.take()).isNull()
    }

    @Test
    fun `store replaces previous value and clear drops it`() {
        val holder = EphemeralPassword()
        holder.store("first")
        holder.store("second")
        assertThat(holder.take()).isEqualTo("second")

        holder.store("third")
        holder.clear()
        assertThat(holder.take()).isNull()
    }
}
