package com.example.chatloop;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.graph.ModelGraphAgent;
import org.springframework.ai.agent.graph.NodeEvent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.agent.graph.builtins.ToolCallLoop;
import org.springframework.ai.agent.session.SessionFeature;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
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

    Graph<String, String> toolLoop = ToolCallLoop.builder()
        .inputType(String.class)
        .outputType(String.class)
        .build();

    Node<String, String> recommend =
        AgentNodes.subgraph("recommend", toolLoop);

    Node<String, String> critique = AgentNodes.builder("critique")
        .inputType(String.class)
        .outputType(String.class)
        .actionWithModel((input, ctx) ->
            ctx.call(new UserMessage("""
              Critically evaluate your recommendation
              against the user's original requirements
              and the available games in our catalog.
              Identify any shortcomings, inaccuracies,
              or potential mismatches.
              """)).getText())
        .build();

    Node<String, String> refine = AgentNodes.builder("refine")
        .inputType(String.class)
        .outputType(String.class)
        .actionWithModel((input, ctx) ->
            ctx.call(new UserMessage("""
              Taking your critique into consideration,
              provide a final recommendation. If necessary,
              recommend a different game from the catalog
              results that better fits the user's requirements.
              """)).getText())
        .build();

    Graph<String, String> graph = Graph.sequence(recommend)
        .then(critique)
        .then(refine)
        .build();

    return ModelGraphAgent.builder(graph, chatModel)
        .instructions("""
          You are a knowledgeable board game enthusiast
          working at a board game cafe.

          Recommend board games based on the user's
          preferences and explain why they are a good fit.

          Only recommend games available in our catalog.
          Consult the available tools to obtain catalog
          information for your initial recommendation.
          Use the existing catalog results when critiquing
          and refining your recommendation.
          """)
        .tools(boardGameTools)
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
