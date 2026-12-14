package id.dagara.app.ui.common

sealed interface UiText {
    data class DynamicString(val value: String) : UiText
}
