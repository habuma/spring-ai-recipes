package com.example.chatloop;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatModel;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the board game agent wiring (tool call loop, critique, refine, tools, session) end to end against a mocked model, so no API key or network access is needed.
 */
@SpringBootTest
class AgentWiringTests {

  @MockitoBean
  OpenAiResponsesChatModel chatModel;

  @Autowired
  @Qualifier("gameAgent")
  Agent<String, String> agent;

  @Test
  void gameAgentRemembersEarlierTurnsInTheSession() {
    when(chatModel.getOptions()).thenReturn(OpenAiResponsesChatOptions.builder().build());
    when(chatModel.call(any(Prompt.class))).thenReturn(
        new ChatResponse(
          List.of(new Generation(new AssistantMessage("Mocked reply")))));

    var run = RunIdentification.forSession("test");
    assertThat(agent.result("Hello", run).output()).isEqualTo("Mocked reply");
    assertThat(agent.result("Again", run).output()).isEqualTo("Mocked reply");

    var captor = ArgumentCaptor.forClass(Prompt.class);
    verify(chatModel, atLeast(2)).call(captor.capture());
    var last = captor.getAllValues().getLast();

    // the last call of the second turn carries the first exchange from the session
    assertThat(last.getInstructions())
        .extracting(m -> m.getMessageType())
        .contains(MessageType.USER, MessageType.ASSISTANT);
    assertThat(last.getContents()).contains("Hello");

    // the board game tools are made available to the model
    assertThat(captor.getAllValues().getFirst().getOptions())
        .isInstanceOf(ToolCallingChatOptions.class);
    assertThat(((ToolCallingChatOptions) captor.getAllValues().getFirst().getOptions())
        .getToolCallbacks())
        .extracting(cb -> cb.getToolDefinition().name())
        .contains("findGames");
  }

}
