package com.example.chatloop;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentLifecycleEvent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.agent.session.SessionFeature;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfig {

  private static final Logger logger = LoggerFactory.getLogger(AgentConfig.class);

  @Bean
  SessionRepository sessionRepository() {
    return InMemorySessionRepository.builder().build();
  }

  @Bean
  Agent<String, ClassifiedRequest> classificationAgent(
      ChatClient.Builder chatClientBuilder) {

    var chatClient = chatClientBuilder
        .defaultSystem("""
            You are a customer support request classifier.

            Classify the customer's request into one of
            the following categories:

            - BILLING: Questions about payments, invoices,
              charges, refunds, or subscriptions.
            - TECHNICAL: Questions about product functionality,
              errors, configuration, or troubleshooting.

            Include the original customer question verbatim
            along with its classification.

            Do not attempt to answer the question.
            """)
        .build();

    return ChatClientAgent.builder(chatClient)
        .name("classification")
        .description("Classifies customer support requests")
        .outputType(ClassifiedRequest.class)
        .build();
  }

  @Bean
  Agent<String, String> billingAgent(
      ChatClient.Builder chatClientBuilder) {

    var chatClient = chatClientBuilder
        .defaultSystem("""
            You are a billing support assistant.
            Write a brief, helpful response to the customer.
            Do not promise refunds. Say that the billing team will review the account.
            """)
        .build();

    return ChatClientAgent.builder(chatClient)
        .name("billing")
        .description("Handles customer billing questions")
        .build();
  }

  @Bean
  Agent<String, String> technicalAgent(
      ChatClient.Builder chatClientBuilder) {

    var chatClient = chatClientBuilder
        .defaultSystem("""
            You are a technical support assistant.
            Write a brief, helpful response to the customer.
            Suggest one or two practical troubleshooting steps or
            ask if they have tried turning it off and then back on again.
            """)
        .build();

    return ChatClientAgent.builder(chatClient)
        .name("technical")
        .description("Handles technical support questions")
        .build();
  }

  @Bean
  Agent<String, String> customerSupportAgent(
      SessionService sessionService,
      Agent<String, ClassifiedRequest> classificationAgent,
      @Qualifier("billingAgent") Agent<String, String> billingAgent,
      @Qualifier("technicalAgent") Agent<String, String> technicalAgent) {

    var classify = AgentNodes.subAgent("classify", classificationAgent);
    var billing = AgentNodes.subAgent("billing", billingAgent);
    var technical = AgentNodes.subAgent("technical", technicalAgent);

    var graph = Graph.builder()
        .inputType(String.class)
        .outputType(String.class)
        .build(g -> g
            .edge(g.start, classify)
            .edge(classify, billing,
                r -> r.category() == SupportCategory.BILLING,
                ClassifiedRequest::question)
            .edge(classify, technical,
                r -> r.category() == SupportCategory.TECHNICAL,
                ClassifiedRequest::question)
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
        .listener(AgentListener.of(AgentLifecycleEvent.AgentStartedEvent.class, event -> {
          if (!event.path().isEmpty()) {
            logger.info("Invoking agent: {}", event.path());
          }
        }))
        .build();
  }

}
