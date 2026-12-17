package com.example.chatloop;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.graph.ModelGraphAgent;
import org.springframework.ai.agent.graph.NodeEvent;
import org.springframework.ai.agent.graph.builtins.ToolCallLoop;
import org.springframework.ai.agent.session.SessionFeature;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfig {

  @Bean
  SessionRepository sessionRepository() {
    return InMemorySessionRepository.builder().build();
  }

  @Bean
  Agent<String, String> gameAgent(
      ChatModel chatModel,
      SessionService sessionService,
      BoardGameTools boardGameTools) {

    Graph<String, String> graph = ToolCallLoop.builder()
        .inputType(String.class)
        .outputType(String.class)
        .build();

    return ModelGraphAgent.builder(graph, chatModel)
        .instructions("""
            You are a knowledgeable board game enthusiast
            working at a board game cafe.

            Recommend board games based on the user's
            preferences and explain why they are a good fit.

            Only recommend games available in our catalog.
            Always consult the available tools before
            making a recommendation.
            """)
        .tools(boardGameTools)
        .enable(new SessionFeature(
            sessionService,
            new TurnCountTrigger(20),
            WindowCompactionStrategy.builder()
                .lastTurns(10)
                .build()))
        .listener(AgentListener.of(
            NodeEvent.class, event -> {
              if (event instanceof NodeEvent.NodeStartedEvent nodeStartedEvent) {
                System.out.println(" ~~~ " + nodeStartedEvent.node());
              }
            }))
        .build();
  }

}
