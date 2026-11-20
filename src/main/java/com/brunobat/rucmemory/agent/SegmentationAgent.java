package com.brunobat.rucmemory.agent;

import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface SegmentationAgent {

    @UserMessage("""
        Você está a analisar a transcrição de uma emissão de 1 hora da Rádio Universidade de Coimbra.

        A transcrição está dividida em segmentos com timestamps (em segundos).
        O seu objetivo é identificar blocos/programas dentro desta hora.
        Exemplos de blocos: noticiário, programa de música, entrevista, desporto, publicidade/jingles.

        Regra:
        - Sempre que começar ou terminar um programa/ rubrica diferente,
          deve criar um novo segmento.
        - Não precisa de ser perfeito, mas evite segmentos demasiado curtos (< 60 segundos) 
          exceto se forem claramente blocos de publicidade ou marcadores horários.

        Formato de saída:
        Devolva **apenas** um array JSON. Cada elemento:
        {
          "start_second": <number>,
          "end_second": <number>,
          "label": "<short_label>"
        }

        Exemplos de label: "NEWS", "MUSIC_SHOW", "SPORTS_SHOW", "INTERVIEW", "ADS", "MISC".

        TRANSCRIÇÃO (com timestamps):
        {{transcriptWithTimestamps}}
        """)
    String segmentBroadcast(@V("transcriptWithTimestamps") String transcriptWithTimestamps);
}
