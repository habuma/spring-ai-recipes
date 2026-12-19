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
 * Verifies the customer support agent wiring (graph, sub-agents, session) end to end against a mocked model, so no API key or network access is needed.
 */
@SpringBootTest
class AgentWiringTests {

  @MockitoBean
  OpenAiResponsesChatModel chatModel;

  @Autowired
  @Qualifier("customerSupportAgent")
  Agent<String, String> agent;

  @Test
  void customerSupportAgentRoutesAndRemembersEarlierTurnsInTheSession() {
    when(chatModel.getOptions()).thenReturn(OpenAiResponsesChatOptions.builder().build());
    when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
      Prompt prompt = invocation.getArgument(0);
      var reply = prompt.getContents().contains("Classify the customer's")
          ? "{\"question\":\"Hello\",\"category\":\"BILLING\"}"
          : "Mocked reply";
      return new ChatResponse(
          List.of(new Generation(new AssistantMessage(reply))));
    });

    var run = RunIdentification.forSession("test");
    assertThat(agent.result("Hello", run).output()).isEqualTo("Mocked reply");
    assertThat(agent.result("Again", run).output()).isEqualTo("Mocked reply");

    var captor = ArgumentCaptor.forClass(Prompt.class);
    verify(chatModel, atLeast(2)).call(captor.capture());
    var calls = captor.getAllValues();

    // a BILLING classification routes to the billing agent
    assertThat(calls).anyMatch(p -> p.getContents().contains("billing"));
    assertThat(calls).noneMatch(p -> p.getContents().contains("troubleshooting steps"));

    // the last call of the second turn carries the first exchange from the session
    var last = calls.getLast();
    assertThat(last.getInstructions())
        .extracting(m -> m.getMessageType())
        .contains(MessageType.USER, MessageType.ASSISTANT);
    assertThat(last.getContents()).contains("Hello");
  }

}
