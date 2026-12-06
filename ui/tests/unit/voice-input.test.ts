import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  appendTranscript,
  applyMicAvailability,
  getSpeechRecognitionCtor,
  VoiceInputController,
} from '../../src/voice-input.js';
import { CSS_CLASSES } from '../../src/constants.js';

describe('voice-input', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('hides mic when SpeechRecognition is unavailable', () => {
    const mic = document.createElement('button');
    expect(applyMicAvailability(mic, null)).toBe(false);
    expect(mic.hidden).toBe(true);
  });

  it('appends transcript without auto-sending', () => {
    expect(appendTranscript('', 'hello')).toBe('hello');
    expect(appendTranscript('hi', 'there')).toBe('hi there');
  });

  it('starts and stops recognition, resetting mic state on start failure', () => {
    const mic = document.createElement('button');
    document.body.append(mic);
    const start = vi.fn(() => {
      throw new Error('NotAllowedError');
    });
    const stop = vi.fn();
    const Ctor = vi.fn(function (this: {
      continuous: boolean;
      interimResults: boolean;
      lang: string;
      onresult: null;
      onerror: null;
      onend: null;
      start: typeof start;
      stop: typeof stop;
    }) {
      this.continuous = false;
      this.interimResults = false;
      this.lang = '';
      this.onresult = null;
      this.onerror = null;
      this.onend = null;
      this.start = start;
      this.stop = stop;
    });

    const onTranscript = vi.fn();
    const onStateChange = vi.fn();
    const controller = new VoiceInputController(
      () => mic,
      onTranscript,
      onStateChange,
      () => Ctor as unknown as new () => never
    );

    controller.start();
    expect(start).toHaveBeenCalled();
    expect(controller.isListening()).toBe(false);
    expect(mic.classList.contains(CSS_CLASSES.micActive)).toBe(false);

    const startOk = vi.fn();
    const CtorOk = vi.fn(function (this: {
      continuous: boolean;
      interimResults: boolean;
      lang: string;
      onresult: ((event: { results: ArrayLike<{ 0: { transcript: string } }> }) => void) | null;
      onerror: (() => void) | null;
      onend: (() => void) | null;
      start: typeof startOk;
      stop: typeof stop;
    }) {
      this.continuous = false;
      this.interimResults = false;
      this.lang = '';
      this.onresult = null;
      this.onerror = null;
      this.onend = null;
      this.start = startOk;
      this.stop = stop;
    });
    const okController = new VoiceInputController(
      () => mic,
      onTranscript,
      onStateChange,
      () => CtorOk as unknown as new () => never
    );
    okController.start();
    expect(okController.isListening()).toBe(true);
    const instance = CtorOk.mock.instances[0] as {
      onresult: ((event: { results: ArrayLike<{ 0: { transcript: string } }> }) => void) | null;
    };
    instance.onresult?.({ results: [{ 0: { transcript: 'draft fifty' } }] });
    expect(onTranscript).toHaveBeenCalledWith('draft fifty');
    okController.stop();
    expect(stop).toHaveBeenCalled();
    expect(okController.isListening()).toBe(false);
  });

  it('returns null ctor when window APIs are missing', () => {
    expect(getSpeechRecognitionCtor({} as Window & object)).toBeNull();
  });
});
