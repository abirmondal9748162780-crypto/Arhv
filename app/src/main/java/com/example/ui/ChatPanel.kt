package com.example.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ColumbinaPersona
import com.example.model.ChatMessage
import com.example.model.ColumbinaMood
import com.example.model.MessageRole
import com.example.ui.theme.CallEndRed
import com.example.ui.theme.FrostGlassBorder
import com.example.ui.theme.LunarBlue
import com.example.ui.theme.MoonPearl
import com.example.ui.theme.MoonlitSurface
import com.example.ui.theme.MoonlitSurfaceElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SilverMist
import com.example.ui.theme.SlateDim

@Composable
fun ChatPanel(
  messages: List<ChatMessage>,
  mood: ColumbinaMood,
  isSending: Boolean,
  errorText: String?,
  onSend: (String) -> Unit,
  onStartVoiceCall: () -> Unit,
  onDismissError: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var draft by remember { mutableStateOf("") }
  val listState = rememberLazyListState()

  LaunchedEffect(messages.size, isSending) {
    val lastIdx = (messages.size + if (isSending) 0 else -1).coerceAtLeast(0)
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(lastIdx)
    }
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .widthIn(max = 600.dp)
      .heightIn(max = 430.dp),
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    color = Color(0xCC090D1A),
    border = BorderStroke(1.dp, FrostGlassBorder),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .imePadding(),
    ) {
      // Header bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(mood.color),
        )
        Text(
          text = "Columbina  •  ${mood.label}",
          style = MaterialTheme.typography.titleMedium,
          color = MoonPearl,
          modifier = Modifier
            .weight(1f)
            .padding(start = 10.dp),
        )
        // Quick Live Voice Call button inside chat header
        Surface(
          onClick = onStartVoiceCall,
          shape = CircleShape,
          color = mood.color.copy(alpha = 0.22f),
          border = BorderStroke(1.dp, mood.color.copy(alpha = 0.5f)),
          modifier = Modifier.testTag("chat_live_call_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Call,
              contentDescription = stringResource(R.string.cd_start_voice_call),
              tint = MoonPearl,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "Live Call",
              style = MaterialTheme.typography.labelMedium,
              color = MoonPearl,
            )
          }
        }
        IconButton(
          onClick = onClose,
          modifier = Modifier.testTag("close_chat_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.cd_close),
            tint = SilverMist,
          )
        }
      }

      if (!errorText.isNullOrBlank()) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable { onDismissError() },
          shape = RoundedCornerShape(12.dp),
          color = CallEndRed.copy(alpha = 0.2f),
          border = BorderStroke(1.dp, CallEndRed.copy(alpha = 0.4f)),
        ) {
          Text(
            text = errorText,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFFFC6D0),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      // Message list
      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f, fill = true),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(messages, key = { it.id }) { msg ->
          ChatBubble(msg)
        }
        if (isSending) {
          item(key = "typing") {
            TypingBubble(mood)
          }
        }
      }

      // Starter prompt chips when chat is fresh
      if (messages.size <= 2 && !isSending) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ColumbinaPersona.STARTER_PROMPTS.forEach { prompt ->
            Surface(
              onClick = { onSend(prompt) },
              shape = RoundedCornerShape(18.dp),
              color = MoonlitSurfaceElevated.copy(alpha = 0.85f),
              border = BorderStroke(1.dp, FrostGlassBorder),
            ) {
              Text(
                text = prompt,
                style = MaterialTheme.typography.labelMedium,
                color = SilverMist,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
        }
      }

      // Input bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it },
          placeholder = {
            Text("Speak to Columbina...", color = SlateDim, style = MaterialTheme.typography.bodyMedium)
          },
          maxLines = 3,
          shape = RoundedCornerShape(22.dp),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(
            onSend = {
              if (draft.isNotBlank() && !isSending) {
                onSend(draft)
                draft = ""
              }
            },
          ),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = mood.color.copy(alpha = 0.7f),
            unfocusedBorderColor = FrostGlassBorder,
            focusedTextColor = MoonPearl,
            unfocusedTextColor = MoonPearl,
            cursorColor = LunarBlue,
            focusedContainerColor = MoonlitSurface.copy(alpha = 0.85f),
            unfocusedContainerColor = MoonlitSurface.copy(alpha = 0.65f),
          ),
          modifier = Modifier
            .weight(1f)
            .testTag("chat_message_input"),
        )
        Surface(
          onClick = {
            if (draft.isNotBlank() && !isSending) {
              onSend(draft)
              draft = ""
            }
          },
          shape = CircleShape,
          color = if (draft.isNotBlank() && !isSending) LunarBlue else MoonlitSurfaceElevated,
          modifier = Modifier
            .size(48.dp)
            .testTag("send_message_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = stringResource(R.string.cd_send_message),
              tint = if (draft.isNotBlank() && !isSending) ObsidianVoid else SlateDim,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
  val isUser = message.role == MessageRole.USER
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
  ) {
    Surface(
      shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isUser) 18.dp else 4.dp,
        bottomEnd = if (isUser) 4.dp else 18.dp,
      ),
      color = if (isUser) LunarBlue.copy(alpha = 0.24f) else MoonlitSurfaceElevated.copy(alpha = 0.82f),
      border = BorderStroke(
        1.dp,
        if (isUser) LunarBlue.copy(alpha = 0.45f) else message.mood.color.copy(alpha = 0.30f),
      ),
      modifier = Modifier.widthIn(max = 290.dp),
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(
          text = message.text,
          style = MaterialTheme.typography.bodyMedium,
          color = MoonPearl,
        )
        if (!isUser) {
          Spacer(Modifier.height(4.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(message.mood.color),
            )
            Text(
              text = message.mood.label,
              style = MaterialTheme.typography.labelSmall,
              color = message.mood.color.copy(alpha = 0.9f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TypingBubble(mood: ColumbinaMood) {
  val inf = rememberInfiniteTransition(label = "typing")
  val a1 by inf.animateFloat(0.25f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "d1")
  val a2 by inf.animateFloat(1f, 0.25f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "d2")

  Surface(
    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp),
    color = MoonlitSurfaceElevated.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, mood.color.copy(alpha = 0.25f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      listOf(a1, a2, a1).forEach { alpha ->
        Box(
          modifier = Modifier
            .size(7.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(mood.color),
        )
      }
    }
  }
}
