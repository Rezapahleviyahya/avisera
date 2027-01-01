export type Conversation = { id: string; title: string };
export type Message = { role: "USER" | "ASSISTANT"; content: string };
export type Memory = { id: number; content: string; localOnly: boolean };
export type Providers = { default: string; available: { id: string; models: string[] }[] };
export type Account = { id: number; name: string; balance: number };
export type NewTransaction = {
  type: "EXPENSE" | "INCOME" | "TRANSFER";
  amount: number;
  category: string;
  description: string;
  accountId: number;
  toAccountId: number | null;
  date: string;
};
export type Transaction = {
  id: number;
  type: NewTransaction["type"];
  amount: number;
  category: string;
  description: string;
  account: string;
  toAccount: string | null;
  date: string;
};
export type Summary = {
  month: string;
  income: number;
  expense: number;
  categories: { category: string; spent: number; limit: number | null }[];
  accounts: Account[];
  transactions: Transaction[];
};
export type Proposal = { transaction: NewTransaction; accounts: Account[] };
export type NoteInput = {
  content: string;
  remindDate: string | null;
  remindTime: string | null;
  journalDate: string | null;
};
export type Note = NoteInput & { id: number };
export type EventInput = {
  title: string;
  date: string;
  time: string | null;
  description: string;
  repeat: "NONE" | "DAILY" | "WEEKLY" | "MONTHLY" | "YEARLY";
  /** Weekdays (1 = Monday), days of the month, or month*100+day for yearly. */
  repeatDays: number[];
  repeatUntil: string | null;
};
export type CalendarEvent = EventInput & { id: number; noteId: number | null; startDate: string };
export type MonthView = { month: string; today: string; events: CalendarEvent[] };
export type Version = {
  id: number;
  request: string;
  script: string;
  status: "WRITING" | "READY" | "RUNNING" | "RENDERED" | "FAILED";
  error: string;
};
export type Design = { id: number; name: string; versions: Version[] };
export type ChatEvent =
  | { event: "activity"; data: { text: string } }
  | { event: "eventProposal"; data: EventInput }
  | { event: "proposal"; data: Proposal }
  | { event: "conversation"; data: { id: string } }
  | { event: "delta"; data: { text: string } }
  | { event: "done"; data: Record<string, never> }
  | { event: "error"; data: { message: string } };

/** An expired session reloads the page, which shows the sign-in screen. */
async function request(url: string, init?: RequestInit): Promise<Response> {
  const response = await fetch(url, init);
  if (response.status === 401) window.location.reload();
  return response;
}

export async function getJson<T>(path: string): Promise<T> {
  const response = await request(`/api/v1${path}`);
  if (!response.ok) throw new Error(`Request failed (HTTP ${response.status})`);
  return response.json();
}

export async function remove(path: string): Promise<void> {
  const response = await request(`/api/v1${path}`, { method: "DELETE" });
  if (!response.ok) throw new Error(`Request failed (HTTP ${response.status})`);
}

export async function sendJson(method: "POST" | "PUT", path: string, body: unknown): Promise<void> {
  const response = await request(`/api/v1${path}`, {
    method,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`Request failed (HTTP ${response.status}). Check the values.`);
}

export async function enhance(text: string, provider: string, model: string): Promise<string> {
  const response = await request("/api/v1/enhance", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ text, provider, model }),
  });
  if (!response.ok) throw new Error(`The text could not be enhanced (HTTP ${response.status}).`);
  return (await response.json()).text;
}

/** POSTs JSON and returns the reply; the backend's reason is used as the error message. */
export async function postJson<T>(path: string, body?: unknown): Promise<T> {
  const response = await request(`/api/v1${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  const data = text ? JSON.parse(text) : undefined;
  if (!response.ok) throw Object.assign(new Error(data?.detail ?? data?.message ?? `HTTP ${response.status}`), { status: response.status });
  return data;
}

/** EventSource cannot POST, so the SSE stream is parsed here. */
export async function* streamChat(body: {
  message: string;
  conversationId?: string;
  provider?: string;
  model?: string;
  project?: string;
}): AsyncGenerator<ChatEvent> {
  const response = await request("/api/v1/chat", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok || !response.body) {
    throw new Error(`Request failed (HTTP ${response.status})`);
  }

  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  let buffer = "";
  while (true) {
    const { value, done } = await reader.read();
    if (done) return;
    buffer += value;
    const blocks = buffer.split("\n\n");
    buffer = blocks.pop() ?? "";
    for (const block of blocks) {
      const event = /^event:(.*)$/m.exec(block)?.[1].trim();
      const data = /^data:(.*)$/m.exec(block)?.[1];
      if (event && data) yield { event, data: JSON.parse(data) } as ChatEvent;
    }
  }
}
