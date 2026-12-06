package org.example.muvimatchr.publicops

import org.springframework.beans.factory.annotation.Value
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Operator details for the imprint and privacy page. They come from the environment
 * (MUVIMATCHR_OPERATOR_*), never from the repository.
 */
@RestController
class LegalController(
    @Value("\${legal.operator.name:}") private val name: String,
    @Value("\${legal.operator.address:}") private val address: String,
    @Value("\${legal.operator.email:}") private val email: String,
    @Value("\${legal.operator.hosting:}") private val hosting: String,
    private val sessionCleanup: SessionCleanup,
) {
    @GetMapping("/api/legal")
    fun legal() = LegalInfo(
        operatorName = name.ifBlank { null },
        operatorAddress = address.ifBlank { null },
        operatorEmail = email.ifBlank { null },
        hosting = hosting.ifBlank { null },
        retentionHours = sessionCleanup.retentionHours,
    )
}

data class LegalInfo(
    val operatorName: String?,
    val operatorAddress: String?,
    val operatorEmail: String?,
    val hosting: String?,
    val retentionHours: Long,
)
