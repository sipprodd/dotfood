package dev.dotfood.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed interface CookingInstruction {
    val text: String

    @Serializable
    @SerialName("step")
    data class Step(val number: Int, override val text: String) : CookingInstruction

    @Serializable
    @SerialName("tip")
    data class Tip(override val text: String) : CookingInstruction

    @Serializable
    @SerialName("serving")
    data class Serving(override val text: String) : CookingInstruction

    @Serializable
    @SerialName("paragraph")
    data class Paragraph(override val text: String) : CookingInstruction
}
