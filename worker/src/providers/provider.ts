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
  | { kind: "unsupported" }
  | { kind: "error" };

export interface Provider {
  readonly name: string;
  translate(request: TranslateRequest): Promise<ProviderResult>;
}
