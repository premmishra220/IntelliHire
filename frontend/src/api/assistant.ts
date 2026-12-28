import { apiClient, withAiTimeout } from "@/api/client";
import type {
  AssistantChatRequestDTO,
  AssistantChatResponseDTO,
  AssistantSearchRequestDTO,
  AssistantSearchResponseDTO,
} from "@/types/assistant";
import type { AssistantHealthResponseDTO } from "@/types/dashboard";

export const assistantApi = {
  async chat(payload: AssistantChatRequestDTO): Promise<AssistantChatResponseDTO> {
    const { data } = await apiClient.post<AssistantChatResponseDTO>(
      "/api/assistant/chat",
      payload,
      withAiTimeout()
    );
    return data;
  },

  async search(payload: AssistantSearchRequestDTO): Promise<AssistantSearchResponseDTO> {
    const { data } = await apiClient.post<AssistantSearchResponseDTO>(
      "/api/assistant/search",
      payload,
      withAiTimeout()
    );
    return data;
  },

  async getHealth(): Promise<AssistantHealthResponseDTO> {
    const { data } = await apiClient.get<AssistantHealthResponseDTO>("/api/assistant/health");
    return data;
  },
};
