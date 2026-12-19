package com.example.chatloop;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.responses.OpenAiResponsesChatModel;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Runs against a real cassandra container (skipped when Docker isn't available).
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class PersistentChatMemoryTests {

  @Container
  static final GenericContainer<?> container = new GenericContainer<>("cassandra:latest")
      .withEnv("CASSANDRA_DC", "dc1")
      .withEnv("CASSANDRA_ENDPOINT_SNITCH", "GossipingPropertyFileSnitch")
      .withExposedPorts(9042)
      .waitingFor(Wait.forLogMessage(".*Starting listening for CQL clients.*", 1)
          .withStartupTimeout(Duration.ofMinutes(5)));

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.cassandra.contact-points", () -> container.getHost()
        + ":" + container.getMappedPort(9042));
    registry.add("spring.cassandra.local-datacenter", () -> "dc1");
  }

  @TestConfiguration
  static class StubModel {
    @Bean
    @Primary
    OpenAiResponsesChatModel stubChatModel() {
      var model = Mockito.mock(OpenAiResponsesChatModel.class);
      when(model.getOptions()).thenReturn(OpenAiResponsesChatOptions.builder().build());
      when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(
          List.of(new Generation(new AssistantMessage("Mocked reply")))));
      return model;
    }
  }

  @Autowired
  OpenAiResponsesChatModel chatModel;

  @Autowired
  ChatClient chatClient;

  @Autowired
  ChatMemoryRepository repository;

  @Test
  void messagesRoundTripThroughTheRepository() {
    var conversationId = "roundtrip-" + UUID.randomUUID();

    repository.saveAll(conversationId, List.of(
        new UserMessage("Hello"), new AssistantMessage("Hi there")));

    assertThat(repository.findByConversationId(conversationId))
        .extracting(m -> m.getMessageType().name() + ":" + m.getText())
        .containsExactly("USER:Hello", "ASSISTANT:Hi there");
    assertThat(repository.findConversationIds()).contains(conversationId);

    repository.deleteByConversationId(conversationId);
    assertThat(repository.findByConversationId(conversationId)).isEmpty();
  }

  @Test
  void conversationHistoryIsPersistedAndReplayedToTheModel() {
    var conversationId = "chat-" + UUID.randomUUID();

    chatClient.prompt("Remember the word pineapple")
        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
        .call().content();
    chatClient.prompt("What was the word?")
        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
        .call().content();

    var captor = ArgumentCaptor.forClass(Prompt.class);
    verify(chatModel, atLeast(2)).call(captor.capture());
    var lastPrompt = captor.getValue();

    assertThat(lastPrompt.getContents()).contains("pineapple");
    assertThat(repository.findByConversationId(conversationId)).hasSize(4);
  }

}
