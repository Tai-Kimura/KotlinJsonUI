package com.kotlinjsonui.dynamic.components

import com.kotlinjsonui.dynamic.JsonUINumber
import com.kotlinjsonui.core.jsonUIFontSize
import com.kotlinjsonui.core.DeclaredSpelling
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.kotlinjsonui.components.CustomTextField
import com.kotlinjsonui.components.CustomTextFieldWithMargins
import com.kotlinjsonui.core.Configuration
import com.kotlinjsonui.dynamic.TypedAttrs
import com.kotlinjsonui.dynamic.UnappliedAttributes
import com.kotlinjsonui.dynamic.generated.TextViewAttributes
import com.kotlinjsonui.dynamic.helpers.ColorParser
import com.kotlinjsonui.dynamic.helpers.LayoutPath
import com.kotlinjsonui.dynamic.helpers.ModifierBuilder
import com.kotlinjsonui.dynamic.helpers.ResourceResolver
import com.kotlinjsonui.dynamic.rememberTypedAttrs

/**
 * TextView component → CustomTextField (multiline) / CustomTextFieldWithMargins.
 * Reference: textview_component.rb in kjui_tools.
 *
 * Key differences from TextField:
 * - Default height: 120dp
 * - Default width: fillMaxWidth
 * - Default maxLines: unlimited
 * - singleLine: false
 * - isOutlined: true by default
 */
class DynamicTextViewComponent {
    companion object {
        @Composable
        fun create(json: JsonObject, data: Map<String, Any> = emptyMap()) {
            val context = LocalContext.current
            val a = rememberTypedAttrs(json) { m, canonicalOnly ->
                TextViewAttributes.parse(m, canonicalOnly)
            }
            UnappliedAttributes.check(
                "TextView", json,
                declared = TextViewAttributes.declaredAttributes,
                applied = UnappliedAttributes.COMMON_APPLIED + APPLIED,
                context = context
            )

            // Parse text value with data binding
            val rawText = TypedAttrs.rawString(a.text) ?: ""
            val initialText = ResourceResolver.resolveTextValue(rawText, data, context)
            val textFieldState = rememberTextFieldState(initialText = initialText)

            // Parse placeholder with resource resolution ('placeholder' is a
            // standalone declared row alongside 'hint')
            val rawPlaceholder = a.hint ?: a.placeholder ?: ""
            val placeholderText = ResourceResolver.resolveTextValue(rawPlaceholder, data, context)

            // Enabled state (supports @{binding})
            // `editable` rides the same argument as `enabled`, ANDed with it.
            // It was declared on TextView and read by nobody on the Compose
            // paths — only `lib/xml`, which is frozen. Compose's own `readOnly`
            // would be the closer word, but CustomTextField does not expose it
            // and sjui already settled the semantic by mapping
            // `editable: false` onto `.disabled`, so the two flags AND into
            // the one argument the library does expose. Same resolution the
            // codegen reached (textview_component.rb:481-497), reproduced so
            // the two paths cannot disagree about a disabled field.
            val isEnabled = (TypedAttrs.boolean(a.common.enabled, data) ?: true) &&
                (TypedAttrs.boolean(a.editable, data) ?: true)

            // Text style (supports @{binding})
            val fontSize = TypedAttrs.int(a.fontSize, data) ?: Configuration.TextField.defaultFontSize
            val textColor = ColorParser.parseColorStringWithBinding(
                TypedAttrs.rawString(a.fontColor), data, context
            ) ?: Configuration.TextField.defaultTextColor
            // `font` (the weight spelling, or a family name when it is not a
            // weight) and `fontFamily` reached nothing on this component —
            // both rows were parsed and never read (34: `TextView/font` and
            // `TextView/fontFamily` pixel-identical to their controls). sjui
            // reads the same `fontFamily || font` order
            // (textview_converter.rb:146).
            val fieldFontSpelling = TypedAttrs.string(a.font, data)
            val fieldFontWeight = ResourceResolver.fontWeightFor(fieldFontSpelling)
            val fieldFontFamily = ResourceResolver.resolveFontFamily(
                TypedAttrs.string(a.fontFamily, data), fieldFontSpelling, context
            )
            // Through the app's fontProvider whatever the view declares (P1, as the generated TextView does):
            // FontSpec carries the family name, weight and size it declares; the family the provider leaves null is
            // the res/font lookup above, the other null slots the view's own.
            val providedFont = ResourceResolver.providerFont(
                family = TypedAttrs.string(a.fontFamily, data)
                    ?: fieldFontSpelling?.takeIf { ResourceResolver.fontWeightFor(it) == null },
                weight = fieldFontWeight,
                size = TypedAttrs.int(a.fontSize, data)?.sp,
                fallbackFamily = fieldFontFamily,
            )

            // The node's background, or null: CustomTextField then takes its
            // own defaults, the focused one included — what kjui's codegen
            // hands it (backgroundColor only when declared). highlightBackground
            // is not the focused background (the orchestrator's ruling, jsonui-cli 1.9.0): it
            // is the colour while `highlighted` holds, which only a View
            // declares; it was read here as the focus colour, a meaning no
            // other path gave it.
            val backgroundColor = DynamicTextFieldComponent.fieldBackground(a.common, data, context)
            val disabledBackgroundColor = DynamicTextFieldComponent.fieldDisabledBackground(a.common, data, context)
            // tintColor is the caret — the accent of what can be operated (4f
            // ruling, 2026-09-26), as on TextField; TextView passed none. None
            // declared: CustomTextField's own caret colour.
            val cursorColor = ColorParser.parseColorStringWithBinding(
                TypedAttrs.rawString(a.common.tintColor), data, context
            )

            // Border color (supports @{binding})
            val borderColor = ColorParser.parseColorStringWithBinding(
                TypedAttrs.rawString(a.common.borderColor), data, context
            ) ?: Configuration.TextField.defaultBorderColor

            // Shape
            // No cornerRadius: square, as on iOS and the web (the requester's ruling 2026-11-15,
            // jsonui-cli ticket jui-button-default-corner-radius-differs; it was 8).
            val cornerRadius = TypedAttrs.float(a.common.cornerRadius, data) ?: 0f
            val shape = RoundedCornerShape(cornerRadius.dp)

            // isOutlined (default true for TextView)
            val isOutlined = true
            // The outline's width, as on a TextField. Undeclared is Material's.
            val borderWidth = TypedAttrs.float(a.common.borderWidth, data)?.dp

            // Max lines ('maxLines' is an undeclared legacy runtime extra;
            // default unlimited for TextView)
            val maxLines = JsonUINumber.int(TypedAttrs.undeclared(json, "maxLines")) ?: Int.MAX_VALUE

            // Keyboard options
            val keyboardOptions = buildKeyboardOptions(a, data)

            // Container inset → contentPadding. `edgeInset` is the UIKit
            // spelling of the same content inset and takes the same shapes;
            // the codegen has read `containerInset || edgeInset` all along
            // (textview_component.rb:325) while this path read only the first,
            // so `TextView/edgeInset__static` rendered its control on android
            // where ios and web inset the text. The SSoT says as much in the
            // declaration itself: "Unimplemented on the Compose TextView path,
            // not impossible."
            val contentPadding = buildContainerInset(a.containerInset ?: a.edgeInset)

            // TextFieldState sync with data binding
            val viewId = LayoutPath.viewId(json)

            // `autoFocus`: the field takes the focus (and the keyboard) at the
            // first composition; the requester sits on the field's own node.
            val autoFocus = a.autoFocus == true
            val autoFocusRequester = remember { FocusRequester() }
            DynamicAutoFocus(autoFocus, autoFocusRequester)

            // What composition holds is behind while keys are arriving, so a value
            // this field sent is its own echo and is not written back: writing it put
            // an older value over a newer key, and the next effect sent that older
            // value out (ticket 2026-11-07-kjui-textfield-stale-value-overwrites-newer-
            // key). A value it did not send is the view model's word.
            val sentText = remember { ArrayDeque<String>() }

            // `maxLength` (written or bound): 0 or unset is no limit. Keyed on the
            // text alone, as TextField's is, so a limit that shrinks cuts the text
            // at the next edit and a change of the limit alone cuts nothing.
            val maxLength = rememberUpdatedState(TypedAttrs.int(a.maxLength, data) ?: 0)
            LaunchedEffect(textFieldState.text) {
                val limit = maxLength.value
                if (limit > 0 && textFieldState.text.length > limit) {
                    textFieldState.edit { replace(limit, length, "") }
                }
            }

            LaunchedEffect(initialText) {
                val echo = sentText.indexOf(initialText)
                if (echo >= 0) {
                    repeat(echo + 1) { sentText.removeFirst() }
                } else if (textFieldState.text.toString() != initialText) {
                    textFieldState.edit { replace(0, length, initialText) }
                }
            }

            // The field's own changes, not composition's view of them: a key and a delete
            // can come and go between two compositions.
            val heldData = rememberUpdatedState(data)
            val heldText = rememberUpdatedState(initialText)
            LaunchedEffect(textFieldState, rawText, a.onTextChange) {
              snapshotFlow { textFieldState.text.toString() }.collect { newValue ->
                if (newValue != (sentText.lastOrNull() ?: heldText.value)) {
                    // A host that does not write the value back never echoes.
                    if (sentText.size >= 32) sentText.removeFirst()
                    sentText.addLast(newValue)
                    if (rawText.contains("@{")) {
                        val variable = extractBindingVariable(rawText)
                        variable?.let { varName ->
                            val updateData = heldData.value["updateData"]
                            if (updateData is Function<*>) {
                                try {
                                    @Suppress("UNCHECKED_CAST")
                                    (updateData as (Map<String, Any>) -> Unit)(mapOf(varName to newValue))
                                } catch (_: Exception) {}
                            }
                        }
                    }
                    val onTextChangeHandler = a.onTextChange
                    if (onTextChangeHandler != null) {
                        ModifierBuilder.resolveEventHandler(onTextChangeHandler, heldData.value, viewId, newValue)
                    }
                }
              }
            }

            // Placeholder. hintColor styles it (33 cross-effect: android
            // rendered the default gray for a declared hintColor).
            // hintAttributes.fontColor outranks the flat hintColor.
            val hintColor = ColorParser.parseColorStringWithBinding(
                ResourceResolver.nestedString(a.hintAttributes, "fontColor")
                    ?: TypedAttrs.rawString(a.hintColor), data, context
            )
            val placeholder: @Composable (() -> Unit)? = if (placeholderText.isNotEmpty()) {
                buildPlaceholder(a, placeholderText, TypedAttrs.int(a.fontSize, data), hintColor, json)
            } else null

            // Check margins
            val hasMargins = hasMarginAttributes(json)

            if (hasMargins) {
                // The standard stages, split: the margins and what follows
                // them on the box, the size and paddings on the field. The
                // box wraps the field, so what follows the margins covers the
                // field. offset was not applied on this branch at all, and
                // shadow and the click on neither; applyClickable also
                // applies `enabled`, userInteractionEnabled and the node's
                // long press, pan and pinch, as on every component.
                var boxModifier: Modifier = Modifier
                boxModifier = ModifierBuilder.applyMargins(boxModifier, json, data)
                boxModifier = ModifierBuilder.applyOffset(boxModifier, json, data)
                // testTag after offset, before alpha: the tagged box is the drawn box
                // (margins and offset outside it) — ticket kjui-a11y-bounds-of-a-margined-view-include-its-margin.
                boxModifier = ModifierBuilder.applyTestTag(boxModifier, json)
                boxModifier = ModifierBuilder.applyAlpha(boxModifier, json, data)
                boxModifier = ModifierBuilder.applyShadow(boxModifier, json, data, ownShape = shape)
                // A text field's clickable stage is a control's: the gestures and the
                // blocker, no outer click. Its own tap focuses it, and an outer
                // clickable took that action from TalkBack; iOS attaches no tap to
                // a text field and kjui's codegen calls no onClick on one (the tap
                // rule's shape is `none`). The Box carries the tag, the field inside it `enabled`.
                boxModifier = ModifierBuilder.applyControlClickable(
                    boxModifier, json, data, ModifierBuilder.ControlTap.WRAPPER
                )

                // TextField modifier with size (default fillMaxWidth + 120dp height)
                var textFieldModifier = buildTextViewSizeModifier(json, a)
                textFieldModifier = ModifierBuilder.applyPadding(textFieldModifier, json, data)
                if (autoFocus) textFieldModifier = textFieldModifier.focusRequester(autoFocusRequester)

                CustomTextFieldWithMargins(
                    state = textFieldState,
                    boxModifier = boxModifier,
                    textFieldModifier = textFieldModifier,
                    placeholder = placeholder,
                    shape = shape,
                    backgroundColor = backgroundColor,
                    borderColor = borderColor,
                    isOutlined = isOutlined,
                    borderWidth = borderWidth,
                    disabledBackgroundColor = disabledBackgroundColor,
                    maxLines = maxLines,
                    singleLine = false,
                    textStyle = TextStyle(
                        fontSize = json.fontSized(providedFont.size ?: fontSize.sp),
                        letterSpacing = json.letterSpaced(),
                        color = textColor,
                        fontWeight = providedFont.weight ?: fieldFontWeight,
                        fontFamily = providedFont.family,
                        fontStyle = providedFont.style
                    ),
                    keyboardOptions = keyboardOptions,
                    contentPadding = contentPadding,
                    enabled = isEnabled,
                    cursorColor = cursorColor
                )
            } else {
                // Regular modifier with size (default fillMaxWidth + 120dp height)
                var modifier = buildTextViewSizeModifier(json, a)
                // offset sits after size and before alpha, the same slot
                // buildModifier uses — outside background/shadow so the
                // decoration moves with the view, inside margins so siblings
                // do not. This chain does not call buildModifier, which is why
                // it needed the line of its own (51-C's warning, measured).
                modifier = ModifierBuilder.applyOffset(modifier, json, data)
                // testTag after offset, before alpha: the tagged box is the drawn box
                // (margins and offset outside it) — ticket kjui-a11y-bounds-of-a-margined-view-include-its-margin.
                modifier = ModifierBuilder.applyTestTag(modifier, json)
                modifier = ModifierBuilder.applyAlpha(modifier, json, data)
                // shadow and the click, which this chain did not apply;
                // applyClickable also applies `enabled`,
                // userInteractionEnabled and the node's long press, pan and
                // pinch, as on every component. The background, radius and
                // border are the field's own parameters.
                modifier = ModifierBuilder.applyShadow(modifier, json, data, ownShape = shape)
                // A text field's clickable stage is a control's: the gestures and the
                // blocker, no outer click. Its own tap focuses it, and an outer
                // clickable took that action from TalkBack; iOS attaches no tap to
                // a text field and kjui's codegen calls no onClick on one (the tap
                // rule's shape is `none`). The field carries `enabled` on this node.
                modifier = ModifierBuilder.applyControlClickable(
                    modifier, json, data, ModifierBuilder.ControlTap.ENABLED_ON_NODE
                )
                modifier = ModifierBuilder.applyPadding(modifier, json, data)
                if (autoFocus) modifier = modifier.focusRequester(autoFocusRequester)

                CustomTextField(
                    state = textFieldState,
                    modifier = modifier,
                    placeholder = placeholder,
                    shape = shape,
                    backgroundColor = backgroundColor,
                    borderColor = borderColor,
                    isOutlined = isOutlined,
                    borderWidth = borderWidth,
                    disabledBackgroundColor = disabledBackgroundColor,
                    maxLines = maxLines,
                    singleLine = false,
                    textStyle = TextStyle(
                        fontSize = json.fontSized(providedFont.size ?: fontSize.sp),
                        letterSpacing = json.letterSpaced(),
                        color = textColor,
                        fontWeight = providedFont.weight ?: fieldFontWeight,
                        fontFamily = providedFont.family,
                        fontStyle = providedFont.style
                    ),
                    keyboardOptions = keyboardOptions,
                    contentPadding = contentPadding,
                    enabled = isEnabled,
                    cursorColor = cursorColor
                )
            }
        }

        // ── Helpers ──

        /** TextView-specific attributes this component applies (see UnappliedAttributes). */
        private val APPLIED: Set<String> = setOf(
            "text", "hint", "placeholder", "enabled", "disabledBackground", "editable", "fontSize", "fontColor",
            "containerInset", "edgeInset", "keyboardType", "input",
            "returnKeyType", "onTextChange", "hintLineHeightMultiple", "maxLength",
            "hintFontSize", "hintColor", "hintAttributes", "flexible",
            "font", "fontFamily", "hintFont", "tintColor", "autoFocus",
            // declared by the SSoT after jsonui-cli 2.3.15 (read here before that as undeclared extras)
            "maxLines"
        )

        /**
         * Two-way write-back target: canonically a single FLAT identifier
         * (no dots, brackets, `??` or `!`) — kept flat by design so the
         * updateData key matches the ViewModel property. A stray `??`
         * default is stripped defensively (whitespace-insensitive).
         */
        private fun extractBindingVariable(text: String): String? {
            val pattern = "@\\{([^}]+)\\}".toRegex()
            val match = pattern.find(text) ?: return null
            return match.groupValues[1].split("??")[0].trim()
        }

        private fun hasMarginAttributes(json: JsonObject): Boolean {
            return TypedAttrs.rawKey(json, "margins") != null || TypedAttrs.rawKey(json, "topMargin") != null || TypedAttrs.rawKey(json, "bottomMargin") != null ||
                    TypedAttrs.rawKey(json, "leftMargin") != null || TypedAttrs.rawKey(json, "rightMargin") != null ||
                    TypedAttrs.rawKey(json, "startMargin") != null || TypedAttrs.rawKey(json, "endMargin") != null ||
                    TypedAttrs.rawKey(json, "marginTop") != null || TypedAttrs.rawKey(json, "marginBottom") != null ||
                    TypedAttrs.rawKey(json, "marginLeft") != null || TypedAttrs.rawKey(json, "marginRight") != null ||
                    TypedAttrs.rawKey(json, "marginStart") != null || TypedAttrs.rawKey(json, "marginEnd") != null
        }

        /**
         * Build size modifier for TextView.
         * Default: fillMaxWidth + 120dp height (matching textview_component.rb).
         * When flexible=true, uses heightIn(min, max) for auto-expanding height.
         */
        private fun buildTextViewSizeModifier(json: JsonObject, a: TextViewAttributes): Modifier {
            var modifier: Modifier = Modifier

            // Width (default fillMaxWidth) — declared as a dimension union
            // (number | keyword string), wider than the string shape this
            // component inspects, so read raw (see TypedAttrs.rawKey)
            val widthElement = TypedAttrs.rawKey(json, "width")
            modifier = when {
                widthElement == null -> modifier.fillMaxWidth()
                widthElement.isJsonPrimitive && widthElement.asJsonPrimitive.isString -> {
                    when (widthElement.asString) {
                        "matchParent", "match_parent" -> modifier.fillMaxWidth()
                        "wrapContent", "wrap_content" -> modifier
                        else -> {
                            JsonUINumber.parse(widthElement.asString)?.toFloat()?.let {
                                modifier.width(it.dp)
                            } ?: modifier.fillMaxWidth()
                        }
                    }
                }
                // A declared numeric width was silently swallowed by the
                // final else and rendered fillMaxWidth — declaration-faithful
                // fix (parity family F5: every TextView fixture with
                // width: 200 rendered full-bleed on dynamic only). Mirrors
                // the height branch below.
                widthElement.isJsonPrimitive && widthElement.asJsonPrimitive.isNumber -> {
                    modifier.width(widthElement.asFloat.dp)
                }
                else -> modifier.fillMaxWidth()
            }

            // flexible: auto-expand height between minHeight and maxHeight
            // (legacy only honored the literal boolean form)
            val isFlexible = a.flexible ?: false

            if (isFlexible) {
                // A declared numeric height is the growth floor when
                // minHeight is absent (codegen: `minHeight || height || 24`).
                val declaredHeight = JsonUINumber.float(TypedAttrs.rawKey(json, "height"))
                val minH = TypedAttrs.static(a.common.minHeight)?.toFloat()
                    ?: declaredHeight ?: 24f
                val maxH = TypedAttrs.static(a.common.maxHeight)?.toFloat()
                modifier = if (maxH != null) {
                    modifier.heightIn(min = minH.dp, max = maxH.dp)
                } else {
                    modifier.heightIn(min = minH.dp)
                }
                return modifier
            }

            // Height (default 120dp) — declared as a dimension union
            // (number | keyword string), wider than the declared type, so
            // read raw (see TypedAttrs.rawKey)
            val heightElement = TypedAttrs.rawKey(json, "height")
            modifier = when {
                heightElement == null -> modifier.height(120.dp)
                heightElement.isJsonPrimitive && heightElement.asJsonPrimitive.isString -> {
                    when (heightElement.asString) {
                        "matchParent", "match_parent" -> modifier.fillMaxHeight()
                        "wrapContent", "wrap_content" -> modifier.wrapContentHeight()
                        else -> {
                            JsonUINumber.parse(heightElement.asString)?.toFloat()?.let {
                                modifier.height(it.dp)
                            } ?: modifier.height(120.dp)
                        }
                    }
                }
                heightElement.isJsonPrimitive && heightElement.asJsonPrimitive.isNumber -> {
                    modifier.height(heightElement.asFloat.dp)
                }
                else -> modifier.height(120.dp)
            }

            return modifier
        }

        @Composable
        private fun buildPlaceholder(
            a: TextViewAttributes,
            text: String,
            declaredFontSize: Int?,
            hintColor: androidx.compose.ui.graphics.Color? = null,
            json: JsonObject
        ): @Composable () -> Unit {
            // The nested bag wins over every flat hint* spelling — the same
            // cascade the codegen placeholder reads
            // (textview_component.rb#build_placeholder `hint_attr(...) || flat`).
            val hintLineHeightMultiple =
                ResourceResolver.nestedNumber(a.hintAttributes, "lineHeightMultiple")?.toFloat()
                    ?: a.hintLineHeightMultiple?.toFloat()
            val hintFontSize = ResourceResolver.nestedNumber(a.hintAttributes, "fontSize")?.toFloat()
                ?: a.hintFontSize?.toFloat()
            // `hintFont` carries the placeholder's WEIGHT spelling, exactly as
            // the codegen placeholder reads it
            // (textview_component.rb:37 `hint_attr('font') || hintFont`,
            // resolved through the same weight table). The row was parsed and
            // never read here (34: `TextView/hintFont` pixel-identical to its
            // control).
            val hintFontWeight = ResourceResolver.fontWeightFor(
                ResourceResolver.nestedString(a.hintAttributes, "font") ?: a.hintFont
            )

            return {
                // Derive from LocalTextStyle — a bare TextStyle() discards the
                // M3 placeholder typography (bodyLarge) and drops to the raw
                // 14sp default, the same theme-destruction bug the Label
                // edgeInset ruling fixed. Only declared fields override.
                // The lineHeight multiple resolves against the hint's own
                // rendered size (declared hintFontSize, else the inherited
                // style size) — the codegen placeholder does the same, and
                // the old TextView-fontSize basis measurably desynced them.
                val base = LocalTextStyle.current
                val effectiveSize = hintFontSize?.let { json.fontSized(it.sp) } ?: base.fontSize
                // Multiple basis: hint size, else the field's DECLARED size,
                // else the inherited M3 size — the exact chain the codegen
                // placeholder resolves at generation time.
                val multipleBasis = hintFontSize
                    ?: declaredFontSize?.toFloat()
                    ?: (if (base.fontSize != androidx.compose.ui.unit.TextUnit.Unspecified) base.fontSize.value else 16f)
                val drawnHint = hintFontSize?.let { json.fontSized(it.sp) } ?: androidx.compose.ui.unit.TextUnit.Unspecified
                // By the text size rule where the hint is drawn by it (a hint size) or has a line of its own; an
                // undeclared hint size follows the system, and so does its line.
                val lineHeight = if (hintLineHeightMultiple == null && hintFontSize == null) base.lineHeight else json.lineHeighted(
                    drawnHint,
                    hintLineHeightMultiple?.let { (multipleBasis * it).sp } ?: androidx.compose.ui.unit.TextUnit.Unspecified
                )
                Text(
                    text = text,
                    style = base.copy(
                        // No hintColor takes TextField's default, not Material's own (another one while disabled).
                        color = hintColor ?: Configuration.TextField.defaultPlaceholderColor,
                        fontSize = effectiveSize,
                        letterSpacing = json.letterSpaced(),
                        fontWeight = hintFontWeight ?: base.fontWeight,
                        lineHeight = lineHeight
                    )
                )
            }
        }

        // keyboardType, input and returnKeyType take a binding: a bound value resolves through
        // the data map and is read through the same table as a written one.
        internal fun buildKeyboardOptions(a: TextViewAttributes, data: Map<String, Any>): KeyboardOptions {
            val keyboardType = DeclaredSpelling.lowered(TypedAttrs.enumStringResolved(a.keyboardType, data) { it.json }, TextViewAttributes.KeyboardType.declaredSpellings)?.let { type ->
                when (type) {
                    "email" -> KeyboardType.Email
                    "number" -> KeyboardType.Number
                    "decimal" -> KeyboardType.Decimal
                    "phone" -> KeyboardType.Phone
                    "url" -> KeyboardType.Uri
                    else -> KeyboardType.Text
                }
            } ?: DeclaredSpelling.lowered(TypedAttrs.enumStringResolved(a.input, data) { it.json }, TextViewAttributes.Input.declaredSpellings)?.let { input ->
                when (input) {
                    "email" -> KeyboardType.Email
                    "number" -> KeyboardType.Number
                    "decimal" -> KeyboardType.Decimal
                    "phone" -> KeyboardType.Phone
                    "url" -> KeyboardType.Uri
                    else -> KeyboardType.Text
                }
            } ?: KeyboardType.Text

            val imeAction = when (TypedAttrs.enumStringResolved(a.returnKeyType, data) { it.json }) {
                "Done" -> ImeAction.Done
                "Next" -> ImeAction.Next
                else -> ImeAction.Default
            }

            return KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction)
        }

        private fun buildContainerInset(inset: Any?): PaddingValues? {
            return when {
                inset is List<*> && inset.all { it is Number } -> {
                    val arr = inset.map { (it as Number).toFloat() }
                    when (arr.size) {
                        4 -> PaddingValues(
                            top = arr[0].dp,
                            end = arr[1].dp,
                            bottom = arr[2].dp,
                            start = arr[3].dp
                        )
                        2 -> PaddingValues(
                            vertical = arr[0].dp,
                            horizontal = arr[1].dp
                        )
                        else -> null
                    }
                }
                inset is Number -> PaddingValues(inset.toFloat().dp)
                else -> null
            }
        }
    }
}
