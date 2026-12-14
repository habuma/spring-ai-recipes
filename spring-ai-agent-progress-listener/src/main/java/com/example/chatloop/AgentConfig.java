package com.example.chatloop;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentLifecycleEvent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.NodeEvent;
import org.springframework.ai.agent.graph.NodeListener;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.agent.serialization.SerializableStorage;
import org.springframework.ai.agent.session.SessionFeature;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ansi.AnsiColor;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.boot.ansi.AnsiStyle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
public class AgentConfig {

  private static final Logger logger = LoggerFactory.getLogger(AgentConfig.class);

  private static final SerializableStorage.Key<String> QUESTION =
      SerializableStorage.Key.of("question", String.class);

  @Bean
  SessionRepository sessionRepository() {
    return InMemorySessionRepository.builder().build();
  }

  @Bean
  Agent<String, SupportCategory> classificationAgent(
      ChatClient.Builder chatClientBuilder) {

    var chatClient = chatClientBuilder.clone()
        .defaultSystem("""
            Classify the customer's support question
            into exactly one of the following categories:
        
            - BILLING: Charges, payments, invoices, and refunds.
            - TECHNICAL: Product usage, errors, and troubleshooting.
            """)
        .build();

    return ChatClientAgent.of(chatClient, SupportCategory.class);
  }

  @Bean
  Agent<String, String> billingAgent(
      ChatClient.Builder chatClientBuilder) {

    return ChatClientAgent.of(
        chatClientBuilder.clone()
            .defaultSystem("""
            You are a customer support agent specializing
            in billing issues. Help the customer resolve
            their billing question.
            """)
            .build());
  }

  @Bean
  Agent<String, String> technicalAgent(
      ChatClient.Builder chatClientBuilder) {

    return ChatClientAgent.of(
        chatClientBuilder.clone()
            .defaultSystem("""
            You are a technical support assistant.
            Write a brief, helpful response to the customer.
            Suggest one or two practical troubleshooting steps or
            ask if they have tried turning it off and then back on again.
            """)
            .build());
  }

  private Node<SupportCategory, String> restoreQuestion(String name) {
    return AgentNodes.builder(name)
        .inputType(SupportCategory.class)
        .outputType(String.class)
        .action((ignored, ctx) ->
          ctx.getStorage().get(QUESTION))
        .build();
  }

  private static final Map<String, String> PROGRESS_MESSAGES = Map.of(
      "classify/", "Analyzing your question...",
      "billing/", "Consulting our billing specialist...",
      "technical/", "Consulting our technical specialist..."
  );

  @Bean
  Agent<String, String> customerSupportAgent(
      SessionService sessionService,
      Agent<String, SupportCategory> classificationAgent,
      @Qualifier("billingAgent") Agent<String, String> billingAgent,
      @Qualifier("technicalAgent") Agent<String, String> technicalAgent) {

    var classify = AgentNodes.subAgent("classify", classificationAgent);
    var billing = AgentNodes.subAgent("billing", billingAgent);
    var technical = AgentNodes.subAgent("technical", technicalAgent);

    var restoreBilling = restoreQuestion("restoreBilling");
    var restoreTechnical = restoreQuestion("restoreTechnical");

    var captureQuestion = AgentNodes.builder("captureQuestion")
        .inputType(String.class)
        .outputType(String.class)
        .action((question, ctx) -> {
          ctx.getStorage().set(QUESTION, question);
          return question;
        })
        .build();

    var graph = Graph.builder()
        .inputType(String.class)
        .outputType(String.class)
        .build(g -> g
            .edge(g.start, captureQuestion)
            .edge(captureQuestion, classify)

            .conditionalEdge(classify, restoreBilling,
                category -> category == SupportCategory.BILLING)
            .conditionalEdge(classify, restoreTechnical,
                category -> category == SupportCategory.TECHNICAL)

            .edge(restoreBilling, billing)
            .edge(restoreTechnical, technical)

            .edge(billing, g.end)
            .edge(technical, g.end));

    return GraphAgent.builder(graph)
        .name("customerSupport")
        .description("Handles customer support requests")
        .enable(new SessionFeature(
            sessionService,
            new TurnCountTrigger(20),
            WindowCompactionStrategy.builder()
                .lastTurns(10)
                .build()))

        // report agent progress using a listener
        .listener(AgentListener.of(
            AgentLifecycleEvent.AgentStartedEvent.class, event -> {
              var message = PROGRESS_MESSAGES.get(event.path());
              if (message != null) {
                System.out.println(AnsiOutput.toString(
                    AnsiColor.BRIGHT_BLACK,
                    AnsiStyle.ITALIC,
                    "  \u2192 " + message,
                    AnsiStyle.NORMAL));
              }
            }))

        .build();
  }

}
