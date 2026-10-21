import axios from "axios";
import { useEffect, useRef, useState } from "react";
import { FiExternalLink, FiMessageCircle, FiSend, FiX } from "react-icons/fi";
import { useNavigate } from "react-router-dom";
import { sendChatMessage, type ChatSource } from "../../api/chatApi";

interface ChatMessage {
  id: number;
  role: "user" | "assistant";
  content: string;
  sources?: ChatSource[];
}

const welcomeMessage = (): ChatMessage => ({
  id: 0,
  role: "assistant",
  content:
    "찾고 있는 채용공고를 자연어로 물어보세요. 예: 서울의 신입 Spring 백엔드 공고를 알려줘.",
});

const ChatWidget = () => {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [message, setMessage] = useState("");
  const [messages, setMessages] = useState<ChatMessage[]>([welcomeMessage()]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const inputRef = useRef<HTMLTextAreaElement>(null);
  const messagesEndRef = useRef<HTMLDivElement>(null);
  const nextMessageId = useRef(1);

  useEffect(() => {
    if (open) {
      inputRef.current?.focus();
    }
  }, [open]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages, loading]);

  const resetConversation = () => {
    setMessages([welcomeMessage()]);
    setMessage("");
    setError("");
  };

  const submit = async () => {
    const trimmed = message.trim();
    if (trimmed.length < 2 || trimmed.length > 500 || loading) {
      if (trimmed.length > 0 && trimmed.length < 2) {
        setError("질문을 2자 이상 입력해 주세요.");
      }
      return;
    }

    const userMessage: ChatMessage = {
      id: nextMessageId.current++,
      role: "user",
      content: trimmed,
    };
    setMessages((current) => [...current, userMessage]);
    setMessage("");
    setError("");
    setLoading(true);

    try {
      const response = await sendChatMessage(trimmed);
      const data = response.data.data;
      setMessages((current) => [
        ...current,
        {
          id: nextMessageId.current++,
          role: "assistant",
          content: data.answer,
          sources: data.sources,
        },
      ]);
    } catch (requestError: unknown) {
      const serverMessage = axios.isAxiosError(requestError)
        ? requestError.response?.data?.message
        : null;
      setError(
        typeof serverMessage === "string"
          ? serverMessage
          : "답변을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.",
      );
    } finally {
      setLoading(false);
    }
  };

  const openJob = (jobId: number) => {
    resetConversation();
    setOpen(false);
    navigate(`/jobs/${jobId}`);
  };

  return (
    <>
      {open && (
        <section
          aria-label="채용공고 챗봇"
          className="fixed bottom-24 right-4 z-50 flex h-[min(620px,calc(100vh-7rem))] w-[calc(100vw-2rem)] flex-col overflow-hidden rounded-2xl border border-[#DDDDDD] bg-white shadow-2xl sm:right-6 sm:w-[390px]"
        >
          <header className="flex items-center justify-between border-b border-[#E8E8E8] px-4 py-3">
            <div>
              <h2 className="text-[15px] font-semibold text-[#1A1A1A]">JobRadar 챗봇</h2>
              <p className="mt-0.5 text-[11px] text-[#888780]">진행 중인 공고를 기준으로 답변해요</p>
            </div>
            <button
              type="button"
              onClick={() => setOpen(false)}
              aria-label="챗봇 닫기"
              className="rounded-full p-2 text-[#666] hover:bg-[#F5F5F5]"
            >
              <FiX aria-hidden="true" />
            </button>
          </header>

          <div className="flex-1 space-y-3 overflow-y-auto bg-[#FAFAFA] p-4">
            {messages.map((chatMessage) => (
              <div
                key={chatMessage.id}
                className={chatMessage.role === "user" ? "flex justify-end" : "flex justify-start"}
              >
                <div
                  className={`max-w-[88%] rounded-2xl px-3.5 py-2.5 text-[13px] leading-5 ${
                    chatMessage.role === "user"
                      ? "rounded-br-sm bg-[#378ADD] text-white"
                      : "rounded-bl-sm border border-[#E5E5E5] bg-white text-[#333]"
                  }`}
                >
                  <p className="whitespace-pre-wrap">{chatMessage.content}</p>
                  {chatMessage.sources && chatMessage.sources.length > 0 && (
                    <div className="mt-3 space-y-2 border-t border-[#EEEEEE] pt-3">
                      <p className="text-[11px] font-semibold text-[#666]">근거 공고</p>
                      {chatMessage.sources.map((source, index) => (
                        <button
                          key={source.jobId}
                          type="button"
                          onClick={() => openJob(source.jobId)}
                          className="block w-full rounded-lg border border-[#E1EAF3] bg-[#F7FBFF] p-2.5 text-left transition-colors hover:bg-[#EEF7FF]"
                        >
                          <span className="flex items-start justify-between gap-2">
                            <span className="min-w-0">
                              <span className="block text-[11px] text-[#378ADD]">[{index + 1}] {source.company}</span>
                              <span className="mt-0.5 block break-words font-medium text-[#222]">{source.title}</span>
                              <span className="mt-0.5 block text-[11px] text-[#777]">{source.location}</span>
                            </span>
                            <FiExternalLink className="mt-1 shrink-0 text-[#888]" aria-hidden="true" />
                          </span>
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            ))}
            {loading && (
              <div className="flex justify-start" role="status" aria-live="polite">
                <div className="rounded-2xl rounded-bl-sm border border-[#E5E5E5] bg-white px-3.5 py-2.5 text-[13px] text-[#666]">
                  관련 공고를 찾고 있어요…
                </div>
              </div>
            )}
            <div ref={messagesEndRef} />
          </div>

          <div className="border-t border-[#E8E8E8] bg-white p-3">
            {error && (
              <p className="mb-2 text-[12px] text-[#E24B4A]" role="alert">
                {error}
              </p>
            )}
            <div className="flex items-end gap-2 rounded-xl border border-[#D8D8D8] px-3 py-2 focus-within:border-[#378ADD]">
              <textarea
                ref={inputRef}
                value={message}
                onChange={(event) => setMessage(event.target.value.slice(0, 500))}
                onKeyDown={(event) => {
                  if (event.key === "Enter" && !event.shiftKey) {
                    event.preventDefault();
                    void submit();
                  }
                }}
                disabled={loading}
                rows={2}
                maxLength={500}
                aria-label="채용공고 질문"
                placeholder="원하는 공고를 질문해 보세요"
                className="max-h-24 min-h-10 flex-1 resize-none bg-transparent text-[13px] leading-5 outline-none placeholder:text-[#AAAAAA] disabled:opacity-60"
              />
              <button
                type="button"
                onClick={() => void submit()}
                disabled={loading || message.trim().length < 2}
                aria-label="질문 보내기"
                className="mb-0.5 rounded-full bg-[#378ADD] p-2 text-white transition-colors hover:bg-[#2E7CC5] disabled:cursor-not-allowed disabled:bg-[#C7D9E9]"
              >
                <FiSend aria-hidden="true" />
              </button>
            </div>
            <p className="mt-1.5 text-right text-[10px] text-[#999]">{message.length}/500</p>
          </div>
        </section>
      )}

      <button
        type="button"
        onClick={() => setOpen((current) => !current)}
        aria-label={open ? "챗봇 닫기" : "챗봇 열기"}
        aria-expanded={open}
        className="fixed bottom-5 right-4 z-50 flex h-14 w-14 items-center justify-center rounded-full bg-[#378ADD] text-2xl text-white shadow-lg transition-transform hover:scale-105 hover:bg-[#2E7CC5] sm:right-6"
      >
        {open ? <FiX aria-hidden="true" /> : <FiMessageCircle aria-hidden="true" />}
      </button>
    </>
  );
};

export default ChatWidget;
