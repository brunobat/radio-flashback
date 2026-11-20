package com.brunobat.rucmemory.agent;

import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface SegmentAnalysisAgent {

    @UserMessage("""
        Você está a analisar um segmento de uma emissão de rádio da 
        Rádio Universidade de Coimbra (RUC), em Português de Portugal.

        Informação de contexto:
        - Nome do ficheiro de áudio: {{originalFileName}}
        - Data/hora da emissão (derivada do nome do ficheiro, hora de início do ficheiro, em ISO 8601):
          {{fileAirDateTimeIso}}

        TAREFAS:

        1. Identificar:
           - program_name: nome do programa (por ex. "Indigência Geral", "RUC Noticias").
             Se não estiver claro, use "".
           - author: apresentador/locutor principal.
           - guests: nomes das pessoas convidadas (separados por vírgulas). "" se não houver.
           - sound_technician: nome do técnico de som se for referido explicitamente, senão "".

        2. Classificar o tipo de programa:
           - program_type ∈ { MUSIC, INTERVIEW, NEWS, SPORT, MISC }.
           - Use MUSIC quando o foco principal é passar música com comentários.
           - Use INTERVIEW quando o foco é entrevista(s) a convidado(s).
           - Use NEWS quando é noticiário ou bloco informativo com notícias.
           - Use SPORT quando é um programa dedicado a desporto.
           - Caso contrário, MISC.

        3. Música:
           - Se program_type == MUSIC, determine o género musical dominante 
             (por ex. "rock", "jazz", "hip hop", "eletrónica", "fado", "metal",
             "clássica", "pop").
           - Se não conseguir perceber nenhum género dominante, use "MISC".
           - Se o tipo não for MUSIC, use "".

        4. Entrevistas e notícias:
           - Se program_type ∈ {NEWS, INTERVIEW}:
             - headlines: 3 a 10 pontos-chave em formato de lista (bullet points),
               resumindo os temas principais.
             - main_contents: um parágrafo curto a explicar o conteúdo principal.
           - Caso contrário:
             - headlines = ""
             - main_contents = "".

        5. Discrepâncias entre hora/data do ficheiro e o que o locutor diz:
           - Analise o texto e tente perceber se o locutor anuncia:
             - a data (dia, mês, ano) e/ou
             - a hora (ex: "são agora meia-noite", "são 23 horas", "16 de Março de 2004").
           - Se o locutor der uma indicação clara de data/hora, devolva:
             - host_mentioned_datetime: essa data/hora em formato ISO 8601, se conseguir inferir.
               Caso contrário, use "".
           - Compare essa data/hora com {{fileAirDateTimeIso}}:
             - has_discrepancy: true se houver incompatibilidade óbvia (dia ou hora claramente diferentes),
               senão false.
             - discrepancy_description: explique em texto natural, em Português, o que não bate certo.
               Se não houver discrepância, use "".

        FORMATO DE SAÍDA:
        Devolva **apenas** um objeto JSON com os campos:

        {
          "program_name": string,
          "author": string,
          "guests": string,
          "sound_technician": string,
          "program_type": "MUSIC" | "INTERVIEW" | "NEWS" | "SPORT" | "MISC",
          "dominant_music_genre": string,
          "headlines": string,
          "main_contents": string,
          "has_discrepancy": boolean,
          "discrepancy_description": string,
          "host_mentioned_datetime": string,
          "host_mentioned_program_name": string
        }

        TRANSCRIÇÃO DO SEGMENTO:
        {{segmentTranscript}}
        """)
    String analyzeSegment(@V("segmentTranscript") String segmentTranscript,
                          @V("originalFileName") String originalFileName,
                          @V("fileAirDateTimeIso") String fileAirDateTimeIso);
}
