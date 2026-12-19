package com.example.graphworkflowhitl;

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.responses.OpenAiResponsesChatModel;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
class SupportGraphTests {

  static final AtomicReference<String> classification = new AtomicReference<>();

  // scripted model: answers the classifier and each support node differently
  @TestConfiguration
  static class ScriptedModel {
    @Bean
    @Primary
    OpenAiResponsesChatModel scriptedChatModel() {
      var model = Mockito.mock(OpenAiResponsesChatModel.class);
      when(model.getOptions()).thenReturn(OpenAiResponsesChatOptions.builder().build());
      when(model.call(any(Prompt.class))).thenAnswer(invocation -> {
        var system = ((Prompt) invocation.getArgument(0))
            .getSystemMessage().getText();
        String reply;
        if (system.contains("Classify the customer support request")) {
          reply = classification.get();
        } else if (system.contains("billing support assistant")) {
          reply = "BILLING-REPLY";
        } else {
          reply = "TECHNICAL-REPLY";
        }
        return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
      });
      return model;
    }
  }

  // the app's console runner would block waiting for stdin
  @MockitoBean(name = "go")
  ApplicationRunner consoleRunner;

  @Autowired
  CompiledGraph supportGraph;

  private RunnableConfig newThread() {
    return RunnableConfig.builder().threadId(java.util.UUID.randomUUID().toString()).build();
  }

  @Test
  void billingQuestionsAreAnsweredWithoutHumanHelp() {
    classification.set("billing");

    var state = supportGraph.invoke(Map.of("user_question", "Help me"), newThread())
        .orElseThrow();

    assertThat(state.data().get("response")).isEqualTo("BILLING-REPLY");
  }

  @Test
  void unclassifiableQuestionsPauseForHumanClassificationThenResume() throws Exception {
    classification.set("unknown");
    var config = newThread();

    var paused = supportGraph.invoke(Map.of("user_question", "Help me"), config)
        .orElseThrow();

    assertThat(paused.data().get("category")).isEqualTo("unknown");
    assertThat(paused.data()).doesNotContainKey("response");

    var resume = supportGraph.getState(config).config().withResume();
    resume = supportGraph.updateState(
        resume, Map.of("category", "billing"), "human-classify");
    var resumed = supportGraph.invoke(Map.of(), resume).orElseThrow();

    assertThat(resumed.data().get("response")).isEqualTo("BILLING-REPLY");
  }

}
