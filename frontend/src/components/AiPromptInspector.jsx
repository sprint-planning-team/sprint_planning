import React, { useState } from 'react';
import { Code2, Copy, Check } from 'lucide-react';
import Modal from './Modal';

export default function AiPromptInspector({ open, onClose, sprint }) {
  const [tab, setTab] = useState('response');
  const [copied, setCopied] = useState(false);

  if (!sprint) return null;
  const text = tab === 'prompt' ? sprint.rawPrompt || '(No prompt recorded)' : sprint.rawAiResponse || '(No JSON recorded)';

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // ignore
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="AI Structured Output Inspector"
      subtitle={`Provider: ${sprint.aiProviderUsed} · Model: ${sprint.aiModelUsed}`}
      maxWidth="max-w-3xl"
      footer={
        <button
          type="button"
          onClick={onClose}
          className="rounded-lg border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
        >
          Close
        </button>
      }
    >
      <div className="flex items-center justify-between gap-3 mb-3">
        <div className="inline-flex rounded-lg bg-slate-100 p-1">
          <button
            type="button"
            onClick={() => setTab('response')}
            className={`rounded-md px-3 py-1.5 text-xs font-semibold transition-colors ${
              tab === 'response' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            Structured JSON Response
          </button>
          <button
            type="button"
            onClick={() => setTab('prompt')}
            className={`rounded-md px-3 py-1.5 text-xs font-semibold transition-colors ${
              tab === 'prompt' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            Prompt Sent to LLM
          </button>
        </div>

        <button
          type="button"
          onClick={handleCopy}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
        >
          {copied ? <Check className="h-3.5 w-3.5 text-emerald-600" /> : <Copy className="h-3.5 w-3.5" />}
          {copied ? 'Copied' : 'Copy'}
        </button>
      </div>

      <div className="rounded-xl bg-slate-950 text-slate-100 border border-slate-800 p-4 overflow-x-auto max-h-[55vh]">
        <div className="flex items-center gap-1.5 text-[10px] text-slate-400 uppercase tracking-wider mb-2">
          <Code2 className="h-3.5 w-3.5" />
          {tab === 'response' ? 'application/json' : 'text/plain'}
        </div>
        <pre className="text-[12px] font-mono leading-relaxed whitespace-pre-wrap break-words">{text}</pre>
      </div>
    </Modal>
  );
}
