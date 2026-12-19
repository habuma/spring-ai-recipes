package com.example.meetspringaiagent;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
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
 * Verifies the board game agent wiring (structured output, session) end to end against a mocked model, so no API key or network access is needed.
 */
@SpringBootTest
class AgentWiringTests {

  @MockitoBean
  OpenAiResponsesChatModel chatModel;

  @Autowired
  @Qualifier("boardGameAgent")
  Agent<String, GameSelections> agent;

  @Test
  void boardGameAgentReturnsStructuredOutputAndRemembersEarlierTurns() {
    when(chatModel.getOptions()).thenReturn(OpenAiResponsesChatOptions.builder().build());
    when(chatModel.call(any(Prompt.class))).thenReturn(
        new ChatResponse(
          List.of(new Generation(new AssistantMessage("""
            {"selections":[{"title":"Catan","playerCount":4,"estimatedPlayTimeMinutes":90,"reason":"Easy to learn"}]}
            """)))));

    var run = RunIdentification.forSession("test");
    var first = agent.result("Hello", run).output();
    assertThat(first.selections()).hasSize(1);
    assertThat(first.selections().getFirst().title()).isEqualTo("Catan");
    agent.result("Again", run);

    var captor = ArgumentCaptor.forClass(Prompt.class);
    verify(chatModel, atLeast(2)).call(captor.capture());
    var last = captor.getAllValues().getLast();

    // the last call of the second turn carries the first exchange from the session
    assertThat(last.getInstructions())
        .extracting(m -> m.getMessageType())
        .contains(MessageType.USER, MessageType.ASSISTANT);
    assertThat(last.getContents()).contains("Hello");
  }

}
