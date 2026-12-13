import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react'
import { CalendarClock, CalendarDays, Info, Minimize2, RotateCcw, Send, ShoppingBag, Sparkles, Stethoscope, Syringe } from 'lucide-react'
import { AI_LIMITS, AI_PROVIDER_NOTICE } from '../../../shared/types/ai'
import { ChatEntryView } from './ChatMessages'
import type { useChat } from './useChat'

// Gợi ý nằm trong phạm vi trả lời (chăm sóc cơ bản, lịch tiêm chung, dữ liệu cá nhân); câu chẩn đoán / sơ cứu bị từ chối theo BR-AI-02, 03.
const QUICK_PROMPTS = [
  { icon: Syringe, query: 'Chó con tiêm phòng dại lúc mấy tuần?' },
  { icon: CalendarDays, query: 'Lịch tiêm của bé nhà tôi' },
  { icon: CalendarClock, query: 'Sắp tới tôi có lịch hẹn không?' },
  { icon: ShoppingBag, query: 'Có sản phẩm nào phù hợp với bé nhà tôi?' },
]

// Khung neo ở góc dưới phải nên kéo góc trên trái ra ngoài là phình to. Cỡ không nhớ qua lần đóng / mở (shortcut: dùng lại cỡ cũ khi cần thì lưu localStorage).
const MIN_SIZE = { w: 320, h: 360 };
const KEY_STEP = 24;
const clampSize = (w: number, h: number) => ({
  w: Math.min(Math.max(w, MIN_SIZE.w), window.innerWidth - 32),
  h: Math.min(Math.max(h, MIN_SIZE.h), window.innerHeight - 128),
});

/** Cửa sổ chat của mascot: tin nhắn, gợi ý nhanh, ô nhập và dòng thông báo bắt buộc BR-AI-25. Đổi cỡ bằng kéo góc trên trái, phím mũi tên, bấm đúp để về mặc định. */
export function ChatWindow({ chat, onClose }: { chat: ReturnType<typeof useChat>; onClose: () => void }) {
  const [text, setText] = useState('')
  // const [noticeCollapsed, setNoticeCollapsed] = useState(false)
  const bottomRef = useRef<HTMLDivElement>(null)
  const box = useRef<HTMLElement>(null)
  const drag = useRef<{ x: number; y: number; w: number; h: number } | null>(null)
  const [size, setSize] = useState<{ w: number; h: number } | null>(null)

  const startDrag = (e: PointerEvent<HTMLButtonElement>) => {
    const r = box.current?.getBoundingClientRect()
    if (!r) return
    drag.current = { x: e.clientX, y: e.clientY, w: r.width, h: r.height }
    e.currentTarget.setPointerCapture?.(e.pointerId)
  }
  const moveDrag = (e: PointerEvent<HTMLButtonElement>) => {
    const d = drag.current
    if (d) setSize(clampSize(d.w + d.x - e.clientX, d.h + d.y - e.clientY))
  }
  const resizeByKey = (e: KeyboardEvent<HTMLButtonElement>) => {
    const grow = { ArrowLeft: [KEY_STEP, 0], ArrowUp: [0, KEY_STEP], ArrowRight: [-KEY_STEP, 0], ArrowDown: [0, -KEY_STEP] }[e.key]
    const r = box.current?.getBoundingClientRect()
    if (!grow || !r) return
    e.preventDefault()
    setSize(clampSize(r.width + grow[0], r.height + grow[1]))
  }

  useEffect(() => {
    // jsdom không có scrollIntoView
    bottomRef.current?.scrollIntoView?.({ behavior: 'smooth' })
  }, [chat.entries, chat.pending])

  const submit = (value: string) => {
    if (!value.trim() || chat.pending) return
    setText('')
    void chat.send(value)
  }

  return (
    <section
      ref={box}
      aria-label="Trò chuyện với trợ lý AI"
      style={size ? { width: size.w, height: size.h, maxHeight: 'none' } : undefined}
      className="ai-chat-window pointer-events-auto relative mb-3 w-[360px] sm:w-[400px] h-[520px] max-h-[80vh] flex flex-col rounded-3xl bg-white shadow-[0_20px_50px_rgba(59,42,30,0.22)] border border-(--color-border-default) overflow-hidden"
    >
      <button
        type="button"
        aria-label="Đổi kích thước khung chat"
        title="Kéo góc để đổi kích thước (hoặc phím mũi tên), bấm đúp để về mặc định"
        onPointerDown={startDrag}
        onPointerMove={moveDrag}
        onPointerUp={() => (drag.current = null)}
        onPointerCancel={() => (drag.current = null)}
        onKeyDown={resizeByKey}
        onDoubleClick={() => setSize(null)}
        className="absolute left-0 top-0 z-10 h-6 w-6 cursor-nwse-resize touch-none p-1 text-white/70 hover:text-white focus-visible:outline-2 focus-visible:outline-white"
      >
        <svg viewBox="0 0 12 12" aria-hidden className="h-3 w-3" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round">
          <path d="M1 7 7 1M1 11 11 1" />
        </svg>
      </button>
      <div className="bg-linear-to-r from-accent via-[#b63d2d] to-accent-hover px-4 py-3.5 text-white flex items-center justify-between shadow-sm">
        <div className="flex items-center gap-3">
          <div className="w-9 h-9 rounded-full bg-white/15 p-1 border border-white/30 flex items-center justify-center">
            <Stethoscope className="w-5 h-5 text-white" aria-hidden />
          </div>
          <div>
            <h3 className="flex items-center gap-1.5 font-bold text-sm tracking-wide leading-none">
              Trợ lý AI PetCare
              <span className="bg-amber-300 text-accent-hover text-[10px] font-extrabold px-1.5 py-0.5 rounded-full uppercase tracking-wider flex items-center gap-0.5">
                <Sparkles size={10} aria-hidden /> AI
              </span>
            </h3>
            <p className="text-[11px] text-white/80 mt-0.5">Chăm sóc cơ bản, dinh dưỡng, lịch tiêm</p>
          </div>
        </div>
        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={chat.reset}
            title="Làm mới cuộc trò chuyện"
            aria-label="Làm mới cuộc trò chuyện"
            className="p-1.5 rounded-lg text-white/80 hover:text-white hover:bg-white/10 transition-colors"
          >
            <RotateCcw size={15} aria-hidden />
          </button>
          <button
            type="button"
            onClick={onClose}
            title="Thu nhỏ"
            aria-label="Thu nhỏ khung chat"
            className="p-1.5 rounded-lg text-white/80 hover:text-white hover:bg-white/10 transition-colors"
          >
            <Minimize2 size={16} aria-hidden />
          </button>
        </div>
      </div>

      {/* BR-AI-25: luôn hiện khi còn chạy gói free của nhà cung cấp; cho phép thu gọn sau khi đọc. */}
      {/* <div className="flex items-start gap-1.5 bg-amber-50 px-3 py-2 text-[11px] leading-snug text-amber-900 border-b border-amber-100">
        <Info size={13} className="mt-px shrink-0" aria-hidden />
        <span className="min-w-0 flex-1">
          {noticeCollapsed ? 'Thông báo về dữ liệu gửi Google AI.' : AI_PROVIDER_NOTICE}
        </span>
        <button
          type="button"
          onClick={() => setNoticeCollapsed((c) => !c)}
          className="shrink-0 font-semibold text-amber-800 underline underline-offset-2 hover:text-amber-950"
        >
          {noticeCollapsed ? 'Chi tiết' : 'Thu gọn'}
        </button>
      </div> */}

      <div role="log" aria-live="polite" className="flex-1 overflow-y-auto p-4 space-y-3 bg-[#fdfbf9] text-xs">
        {chat.entries.map((entry) => (
          <ChatEntryView key={entry.id} entry={entry} onChoosePet={chat.choosePet} />
        ))}
        {chat.pending && (
          <div role="status" className="flex items-center gap-2 text-stone-500 text-[11px] bg-white border border-stone-200/80 px-3 py-2 rounded-2xl rounded-bl-xs w-fit shadow-xs">
            <span className="flex gap-1" aria-hidden>
              <span className="w-1.5 h-1.5 bg-accent rounded-full animate-bounce" />
              <span className="w-1.5 h-1.5 bg-accent rounded-full animate-bounce [animation-delay:0.2s]" />
              <span className="w-1.5 h-1.5 bg-accent rounded-full animate-bounce [animation-delay:0.4s]" />
            </span>
            Trợ lý đang soạn câu trả lời…
          </div>
        )}
        <div ref={bottomRef} />
      </div>

      <div className="px-3 py-2 bg-stone-50 border-t border-stone-100 flex gap-1.5 overflow-x-auto no-scrollbar shrink-0">
        {QUICK_PROMPTS.map((qp) => (
          <button
            key={qp.query}
            type="button"
            disabled={chat.pending}
            onClick={() => submit(qp.query)}
            className="whitespace-nowrap rounded-full bg-white hover:bg-accent hover:text-white border border-stone-200 px-2.5 py-1 text-[11px] font-medium text-stone-700 transition-colors shadow-2xs shrink-0 disabled:opacity-50"
          >
            <qp.icon aria-hidden className="mr-1 inline h-3 w-3 align-[-1px]" />
            {qp.query}
          </button>
        ))}
      </div>

      <form
        className="p-3 bg-white border-t border-stone-200/80 flex items-center gap-2 shrink-0"
        onSubmit={(e) => {
          e.preventDefault()
          submit(text)
        }}
      >
        <input
          type="text"
          aria-label="Câu hỏi cho trợ lý AI"
          value={text}
          maxLength={AI_LIMITS.question}
          onChange={(e) => setText(e.target.value)}
          placeholder="Hỏi về chăm sóc, dinh dưỡng, lịch tiêm…"
          className="flex-1 bg-stone-100 border border-stone-200/80 focus:border-accent rounded-xl px-3 py-2 text-xs text-(--color-text-primary) outline-hidden transition-all"
        />
        <button
          type="submit"
          disabled={!text.trim() || chat.pending}
          className="p-2 rounded-xl bg-accent text-white disabled:opacity-40 disabled:cursor-not-allowed hover:bg-accent-hover transition-colors shrink-0 shadow-xs"
          title="Gửi câu hỏi"
          aria-label="Gửi câu hỏi"
        >
          <Send size={15} aria-hidden />
        </button>
      </form>
    </section>
  )
}
