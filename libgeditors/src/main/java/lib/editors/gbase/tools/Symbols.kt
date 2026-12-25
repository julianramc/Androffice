package lib.editors.gbase.tools

/** The symbols of the "Symbol" panel, by subject, and the ones used last. */
internal object Symbols {

    const val RECENT_COUNT = 16

    val ELECTRICAL = list("Ω µ ° φ ∠ √ Δ Y ρ η cos sin ~ ⎓ ⏚ ⚡ ⌁ ⏻ kV kVA kvar kWh mm² A² ∅ ± ≈ ℃")
    val MATH = list("± × ÷ ⋅ = ≠ ≈ ≡ ≤ ≥ < > ∞ √ ∛ ∑ ∏ ∫ ∬ ∮ ∂ ∇ ∆ ∈ ∉ ⊂ ⊆ ∪ ∩ ∅ ∀ ∃ ∴ ∝ ⊥ ∥ ∠ ¬ ∧ ∨ ⇒ ⇔ ½ ⅓ ¼ ¾ ⅛ % ‰ ¹ ² ³ ⁴ ⁿ ₀ ₁ ₂ ₃ ₙ")
    val GREEK = list("α β γ δ ε ζ η θ ι κ λ μ ν ξ ο π ρ σ τ υ φ χ ψ ω Γ Δ Θ Λ Ξ Π Σ Φ Ψ Ω")
    val ARROWS = list("← → ↑ ↓ ↔ ↕ ⇐ ⇒ ⇑ ⇓ ⇔ ↗ ↘ ↙ ↖ ↩ ↪ ⟶ ⟵ ➔ ▲ ▼ ◀ ▶")
    val MARKS = list("• ◦ ▪ ▫ ● ○ ■ □ ◆ ◇ ★ ☆ ✓ ✔ ✗ ✘ ☐ ☑ ☒ § ¶ † ‡ © ® ™ № ª º « » “ ” ‘ ’ – — … ¿ ¡ € $ £ ¥ ¢ ☎ ✉ ⚠ ♀ ♂")

    /** [used] first among [recent], without repeating it, at most [RECENT_COUNT]. */
    fun use(recent: List<String>, used: String): List<String> = (listOf(used) + recent.filter { it != used }).take(RECENT_COUNT)

    /** As kept in the preferences; the symbols have no spaces. */
    fun store(recent: List<String>): String = recent.joinToString(" ")

    fun restore(stored: String): List<String> = stored.split(' ').filter { it.isNotEmpty() }.take(RECENT_COUNT)

    private fun list(symbols: String) = symbols.split(' ')
}
