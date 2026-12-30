import { CSS_CLASSES } from './constants.js';

export type SpeechRecognitionLike = {
  continuous: boolean;
  interimResults: boolean;
  lang: string;
  onresult: ((event: { results: ArrayLike<{ 0: { transcript: string } }> }) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
  start(): void;
  stop(): void;
};

export type SpeechRecognitionCtor = new () => SpeechRecognitionLike;

export function getSpeechRecognitionCtor(
  scope: Window & {
    SpeechRecognition?: SpeechRecognitionCtor;
    webkitSpeechRecognition?: SpeechRecognitionCtor;
  } = window as Window & {
    SpeechRecognition?: SpeechRecognitionCtor;
    webkitSpeechRecognition?: SpeechRecognitionCtor;
  }
): SpeechRecognitionCtor | null {
  return scope.SpeechRecognition ?? scope.webkitSpeechRecognition ?? null;
}

export function applyMicAvailability(
  mic: HTMLButtonElement | null,
  ctor: SpeechRecognitionCtor | null = getSpeechRecognitionCtor()
): boolean {
  if (!mic) {
    return false;
  }
  if (!ctor) {
    mic.hidden = true;
    return false;
  }
  mic.hidden = false;
  return true;
}

export function appendTranscript(currentValue: string, transcript: string): string {
  const trimmed = transcript.trim();
  if (!trimmed) {
    return currentValue;
  }
  const current = currentValue.trim();
  return current ? `${current} ${trimmed}` : trimmed;
}

export class VoiceInputController {
  private recognition: SpeechRecognitionLike | null = null;
  private listening = false;

  constructor(
    private readonly getMic: () => HTMLButtonElement | null,
    private readonly onTranscript: (text: string) => void,
    private readonly onStateChange: () => void,
    private readonly getCtor: () => SpeechRecognitionCtor | null = getSpeechRecognitionCtor,
    private readonly onError?: (message: string) => void
  ) {}

  isListening(): boolean {
    return this.listening;
  }

  toggle(): void {
    if (this.listening) {
      this.stop();
      return;
    }
    this.start();
  }

  start(): void {
    const SpeechRecognition = this.getCtor();
    const mic = this.getMic();
    if (!SpeechRecognition || !mic) {
      return;
    }

    const recognition = new SpeechRecognition();
    recognition.continuous = false;
    recognition.interimResults = false;
    recognition.lang = 'en-US';
    recognition.onresult = (event) => {
      const transcript = Array.from(event.results)
        .map((result) => result[0]?.transcript ?? '')
        .join(' ')
        .trim();
      if (transcript) {
        this.onTranscript(transcript);
      }
    };
    recognition.onerror = () => {
      this.onError?.('Voice input failed. Check microphone permission and try again.');
      this.stop();
    };
    recognition.onend = () => {
      this.listening = false;
      mic.classList.remove(CSS_CLASSES.micActive);
      mic.setAttribute('aria-pressed', 'false');
      mic.textContent = 'Mic';
      this.recognition = null;
      this.onStateChange();
    };

    this.recognition = recognition;
    this.listening = true;
    mic.classList.add(CSS_CLASSES.micActive);
    mic.setAttribute('aria-pressed', 'true');
    mic.textContent = 'Listening…';
    try {
      recognition.start();
    } catch {
      this.listening = false;
      this.recognition = null;
      mic.classList.remove(CSS_CLASSES.micActive);
      mic.setAttribute('aria-pressed', 'false');
      mic.textContent = 'Mic';
      this.onError?.('Could not start voice input. Check microphone permission.');
    }
    this.onStateChange();
  }

  stop(): void {
    const recognition = this.recognition;
    this.recognition = null;
    this.listening = false;
    const mic = this.getMic();
    mic?.classList.remove(CSS_CLASSES.micActive);
    mic?.setAttribute('aria-pressed', 'false');
    if (mic) {
      mic.textContent = 'Mic';
    }
    if (recognition) {
      try {
        recognition.stop();
      } catch {
        // Ignore InvalidStateError when already stopped.
      }
    }
    this.onStateChange();
  }
}
