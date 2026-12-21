package com.example.springaiagentparallel;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.SelectionPolicy;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.NodeEvent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.agent.serialization.SerializableStorage;
import org.springframework.ai.agent.session.SessionFeature;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.boot.ansi.AnsiColor;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.boot.ansi.AnsiStyle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.List;

@Configuration
public class AgentConfig {

  private static final SerializableStorage.Key<String> REQUEST =
      SerializableStorage.Key.of("request", String.class);

  @Bean
  SessionRepository sessionRepository() {
    return InMemorySessionRepository.builder().build();
  }

  @Bean
  Agent<String, String> warmupAgent(
      ChatClient.Builder chatClientBuilder,
      BoardGameTools boardGameTools) {

    var chatClient = chatClientBuilder.clone()
        .defaultSystem("""
          You are a board game specialist responsible ONLY
          for recommending warm-up games for a board game night.
      
          The user will provide requirements for an entire
          board game night. Use those requirements to inform
          your recommendations, but do NOT plan the entire
          evening.
      
          Recommend two or three short, accessible games
          suitable for starting the evening.
      
          Only recommend games from our catalog.
          Include the playing time and a brief explanation
          of why each game is suitable.
      
          Do not recommend main event or closing games.
          Do not produce a schedule.
      
          Begin your response with "WARM-UP CANDIDATES".
          """)
        .defaultTools(boardGameTools)
        .build();

    return ChatClientAgent.of(chatClient, String.class);
  }

  @Bean
  Agent<String, String> mainEventAgent(
      ChatClient.Builder chatClientBuilder,
      BoardGameTools boardGameTools) {

    var chatClient = chatClientBuilder.clone()
        .defaultSystem("""
          You are a board game specialist responsible ONLY
          for recommending main event games for a board game night.
      
          The user will provide requirements for an entire
          board game night. Use those requirements to inform
          your recommendations, but do NOT plan the entire
          evening.
      
          Recommend two or three substantial games suitable
          for serving as the centerpiece of the evening.
          Consider the players' experience levels and gaming
          preferences.
      
          Leave sufficient time for a warm-up game, a closing
          game, setup, and teaching the rules.
      
          Only recommend games from our catalog.
          Include the playing time and a brief explanation
          of why each game is suitable.
      
          Do not recommend warm-up or closing games.
          Do not produce a schedule.
      
          Begin your response with "MAIN EVENT CANDIDATES".
          """)
        .defaultTools(boardGameTools)
        .build();

    return ChatClientAgent.of(chatClient, String.class);
  }

  @Bean
  Agent<String, String> closerAgent(
      ChatClient.Builder chatClientBuilder,
      BoardGameTools boardGameTools) {

    var chatClient = chatClientBuilder.clone()
        .defaultSystem("""
          You are a board game specialist responsible ONLY
          for recommending closing games for a board game night.
      
          The user will provide requirements for an entire
          board game night. Use those requirements to inform
          your recommendations, but do NOT plan the entire
          evening.
      
          Recommend two or three short, light, entertaining
          games suitable for concluding the evening.
      
          Favor games that are easy to learn, require minimal
          setup, and are enjoyable even when players are tired
          after playing more substantial games.
      
          Only recommend games from our catalog.
          Include the playing time and a brief explanation
          of why each game is suitable.
      
          Do not recommend warm-up or main event games.
          Do not produce a schedule.
      
          Begin your response with "CLOSING GAME CANDIDATES".
          """)
        .defaultTools(boardGameTools)
        .build();

    return ChatClientAgent.of(chatClient, String.class);
  }

  @Bean
  Agent<String, String> plannerAgent(
      ChatClient.Builder chatClientBuilder) {

    var chatClient = chatClientBuilder.clone()
        .defaultSystem("""
          You are responsible for planning an enjoyable
          board game night.

          You will receive candidate games for a warm-up,
          a main event, and a closing game.

          Select one game for each portion of the evening,
          taking into consideration the original request,
          player preferences, and available time.

          Ensure that the total playing time, including
          time for setup and teaching the rules, fits
          within the available time.

          Do not recommend the same game twice.

          Present a schedule for the evening and explain
          why you selected each game.
          """)
//        .defaultAdvisors(new SimpleLoggerAdvisor())
        .build();

    return ChatClientAgent.of(chatClient, String.class);
  }

  @Bean
  Node<String, String> captureRequestNode() {
    return AgentNodes.builder("captureRequest")
        .inputType(String.class)
        .outputType(String.class)
        .action((input, ctx) -> {
          ctx.getRoot().getStorage().set(REQUEST, input);
          return input;
        })
        .build();
  }

  @Bean
  Node<String, String> enrichRecommendationsNode() {
    return AgentNodes.builder("enrichRecommendations")
        .inputType(String.class)
        .outputType(String.class)
        .action((input, ctx) -> {
          var request = ctx.getRoot().getStorage().get(REQUEST);

          return """
            ORIGINAL REQUEST:

            %s

            GAME RECOMMENDATIONS:

            %s
            """.formatted(request, input);
        })
        .build();
  }

  @Bean
  @Primary
  Agent<String, String> gameNightAgent(
      Agent<String, String> warmupAgent,
      Agent<String, String> mainEventAgent,
      Agent<String, String> closerAgent,
      Agent<String, String> plannerAgent,
      Node<String, String> captureRequestNode,
      Node<String, String> enrichRecommendationsNode,
      SessionService sessionService) {

    Node<String, String> recommend = AgentNodes.parallel(
        "recommend",
        List.of(
            AgentNodes.subAgent("warmup", warmupAgent),
            AgentNodes.subAgent("mainEvent", mainEventAgent),
            AgentNodes.subAgent("closer", closerAgent)
        ),
        SelectionPolicy.<String>all(),
        results -> String.join("\n\n", results),
        String.class);

    Node<String, String> plan =
        AgentNodes.subAgent("plan", plannerAgent);

    Graph<String, String> graph = Graph.sequence(captureRequestNode)
        .then(recommend)
        .then(enrichRecommendationsNode)
        .then(plan)
        .build();

    return GraphAgent.builder(graph)
        .enable(new SessionFeature(
            sessionService,
            new TurnCountTrigger(20),
            WindowCompactionStrategy.builder()
                .lastTurns(10)
                .build()))
        .listener(AgentListener.of(
            NodeEvent.NodeStartedEvent.class, event -> {
              System.out.println(AnsiOutput.toString(
                  AnsiColor.BRIGHT_BLACK,
                  AnsiStyle.ITALIC,
                  "  \u2192 " + event.node(),
                  AnsiStyle.NORMAL));
            }))
        .build();
  }


}
