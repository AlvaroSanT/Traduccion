export interface TranslateRequest {
  text: string;
  from: string;
  to: string;
}

export interface Candidate {
  translation: string;
  partOfSpeech?: "NOUN" | "VERB" | "ADJECTIVE" | "ADVERB" | "OTHER";
  confidence?: number;
}

export type ProviderResult =
  | { kind: "ok"; candidates: Candidate[] }
  | { kind: "empty" }
  /** No admite el par. */
  | { kind: "unsupported" }
  | { kind: "noQuota"; retryAfterSeconds: number }
  | { kind: "error" };

export interface Provider {
  readonly name: string;
  translate(request: TranslateRequest): Promise<ProviderResult>;
}
