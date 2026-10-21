import api from "./axios";

export interface ChatSource {
  jobId: number;
  title: string;
  company: string;
  location: string;
  sourceUrl: string;
  score: number;
}

export interface ChatResponse {
  answer: string;
  sources: ChatSource[];
  retrievedCount: number;
}

export const sendChatMessage = (message: string) => {
  return api.post<{ data: ChatResponse }>("/api/chat", { message });
};
