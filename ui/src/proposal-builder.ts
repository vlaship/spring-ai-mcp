import type {
  AccountPayload,
  ClientPayload,
  CreateProposalPayload,
  ModelPayload,
  ProposalCritiqueResponse,
  ProposalDraftResponse,
  ProposalPayload,
  ProposalRationaleResponse,
  RiskPayload,
} from './types.js';
import { critiqueProposal, draftProposal, generateProposalRationale } from './api.js';
import { createProposal, fetchAccounts, fetchClients, fetchModels, fetchRisks } from './mcp-api.js';

export interface ProposalBuilderOptions {
  readonly getUserId: () => string | null;
}

export interface ProposalBuilderState {
  readonly faId: string;
  readonly clients: readonly ClientPayload[];
  readonly client: ClientPayload | null;
  readonly accounts: readonly AccountPayload[];
  readonly selectedAccountIds: readonly string[];
  readonly risks: readonly RiskPayload[];
  readonly risk: RiskPayload | null;
  readonly models: readonly ModelPayload[];
  readonly model: ModelPayload | null;
  readonly amountCurrency: string;
  readonly amountText: string;
  readonly noteText: string;
  readonly isLoading: boolean;
  readonly error: string | null;
  readonly createdProposal: ProposalPayload | null;
  readonly draftRationale: string | null;
  readonly critique: ProposalCritiqueResponse | null;
  readonly generatedRationale: ProposalRationaleResponse | null;
}

const EMPTY_SELECTION = {
  clients: [] as readonly ClientPayload[],
  client: null,
  accounts: [] as readonly AccountPayload[],
  selectedAccountIds: [] as readonly string[],
  risks: [] as readonly RiskPayload[],
  risk: null,
  models: [] as readonly ModelPayload[],
  model: null,
  error: null,
  createdProposal: null,
  draftRationale: null,
  critique: null,
  generatedRationale: null,
};

export class ProposalBuilder {
  private requestSeq = 0;
  private formReady = false;
  private confirmResetPending = false;
  private activeAction: 'fill' | 'challenge' | 'rationale' | 'submit' | null = null;
  private state: ProposalBuilderState = {
    faId: '',
    ...EMPTY_SELECTION,
    amountCurrency: 'USD',
    amountText: '',
    noteText: '',
    isLoading: false,
  };

  constructor(
    private readonly root: HTMLElement,
    private readonly options: ProposalBuilderOptions = { getUserId: () => null }
  ) {
    this.renderShell();
    this.sync();
  }

  getState(): ProposalBuilderState {
    return this.state;
  }

  async setFaId(faId: string): Promise<void> {
    const seq = ++this.requestSeq;
    const trimmed = faId.trim();
    this.state = {
      ...this.state,
      ...EMPTY_SELECTION,
      faId,
      isLoading: trimmed.length === 4,
    };
    this.sync();

    if (trimmed.length !== 4) {
      return;
    }

    try {
      const clients = await fetchClients(trimmed);
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = { ...this.state, clients, isLoading: false, error: null };
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = { ...this.state, isLoading: false, error: errorText(error) };
    }
    this.sync();
  }

  public refresh(): void {
    this.sync();
  }

  async selectClient(clientId: string): Promise<void> {
    const seq = ++this.requestSeq;
    const client = this.state.clients.find((item) => item.id === clientId) ?? null;
    this.state = {
      ...this.state,
      client,
      accounts: [],
      selectedAccountIds: [],
      risks: [],
      risk: null,
      models: [],
      model: null,
      error: null,
      createdProposal: null,
      critique: null,
      draftRationale: null,
      generatedRationale: null,
      isLoading: client !== null,
    };
    this.sync();

    if (!client) {
      return;
    }

    try {
      const [accounts, risks] = await Promise.all([
        fetchAccounts(client),
        fetchRisks(client),
      ]);
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = {
        ...this.state,
        accounts,
        risks,
        selectedAccountIds: accounts.filter((account) => account.status === 'OPEN').map((account) => account.id),
        isLoading: false,
        error: null,
      };
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = { ...this.state, isLoading: false, error: errorText(error) };
    }
    this.sync();
  }

  toggleAccount(accountId: string, checked: boolean): void {
    const account = this.state.accounts.find((item) => item.id === accountId);
    if (!account || !isOpenAccount(account)) {
      return;
    }

    const selected = new Set(this.state.selectedAccountIds);
    if (checked) {
      selected.add(accountId);
    } else {
      selected.delete(accountId);
    }

    this.state = {
      ...this.state,
      selectedAccountIds: [...selected],
      error: null,
      createdProposal: null,
      critique: null,
      draftRationale: null,
      generatedRationale: null,
    };
    this.sync();
  }

  async selectRisk(riskId: string): Promise<void> {
    const seq = ++this.requestSeq;
    const risk = this.state.risks.find((item) => item.id === riskId) ?? null;
    this.state = {
      ...this.state,
      risk,
      models: [],
      model: null,
      error: null,
      createdProposal: null,
      critique: null,
      draftRationale: null,
      generatedRationale: null,
      isLoading: risk !== null,
    };
    this.sync();

    if (!risk) {
      return;
    }

    try {
      const models = await fetchModels(risk);
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = { ...this.state, models, isLoading: false, error: null };
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = { ...this.state, isLoading: false, error: errorText(error) };
    }
    this.sync();
  }

  selectModel(modelId: string): void {
    const model = this.state.models.find((item) => item.id === modelId) ?? null;
    this.state = {
      ...this.state,
      model,
      error: null,
      createdProposal: null,
      critique: null,
      draftRationale: null,
      generatedRationale: null,
    };
    this.sync();
  }

  setAmountText(amountText: string): void {
    this.state = {
      ...this.state,
      amountText,
      error: null,
      createdProposal: null,
      critique: null,
      draftRationale: null,
      generatedRationale: null,
    };
    this.sync();
  }

  setNoteText(noteText: string): void {
    this.state = { ...this.state, noteText, error: null };
    this.sync();
  }

  async fillFromNote(): Promise<void> {
    if (this.state.isLoading) {
      return;
    }

    const userId = this.options.getUserId();
    const note = this.state.noteText.trim();
    if (!userId) {
      this.state = { ...this.state, error: 'Select an advisor before using AI fill.' };
      this.sync();
      return;
    }
    if (!note) {
      this.state = { ...this.state, error: 'Enter a note for AI fill.' };
      this.sync();
      return;
    }

    const seq = ++this.requestSeq;
    this.activeAction = 'fill';
    this.state = {
      ...this.state,
      isLoading: true,
      error: null,
      critique: null,
      draftRationale: null,
      generatedRationale: null,
    };
    this.sync();

    try {
      const draft = await draftProposal(userId, note);
      if (seq !== this.requestSeq) {
        return;
      }
      await this.applyDraft(draft, seq);
      if (seq === this.requestSeq) {
        this.activeAction = null;
        this.sync();
      }
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
      this.activeAction = null;
      this.state = { ...this.state, isLoading: false, error: errorText(error) };
      this.sync();
    }
  }

  async challengeProposal(): Promise<void> {
    if (this.state.isLoading) {
      return;
    }

    const userId = this.options.getUserId();
    if (!userId) {
      this.state = { ...this.state, error: 'Select an advisor before challenging the proposal.' };
      this.sync();
      return;
    }

    const seq = ++this.requestSeq;
    this.activeAction = 'challenge';
    this.state = { ...this.state, isLoading: true, error: null };
    this.sync();

    try {
      const critique = await critiqueProposal(userId, this.buildCritiquePayload());
      if (seq !== this.requestSeq) {
        return;
      }
      this.activeAction = null;
      this.state = { ...this.state, critique, isLoading: false, error: null };
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
      this.activeAction = null;
      this.state = { ...this.state, isLoading: false, error: errorText(error) };
    }
    this.sync();
  }

  async generateRationale(): Promise<void> {
    if (this.state.isLoading) {
      return;
    }

    const userId = this.options.getUserId();
    if (!userId) {
      this.state = { ...this.state, error: 'Select an advisor before generating a rationale.' };
      this.sync();
      return;
    }

    const seq = ++this.requestSeq;
    this.activeAction = 'rationale';
    this.state = { ...this.state, isLoading: true, error: null };
    this.sync();

    try {
      const generatedRationale = await generateProposalRationale(userId, this.buildCritiquePayload());
      if (seq !== this.requestSeq) {
        return;
      }
      this.activeAction = null;
      this.state = {
        ...this.state,
        generatedRationale,
        draftRationale: generatedRationale.rationale,
        isLoading: false,
        error: null,
      };
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
      this.activeAction = null;
      this.state = { ...this.state, isLoading: false, error: errorText(error) };
    }
    this.sync();
  }

  public resetForm(): void {
    this.requestSeq += 1;
    this.confirmResetPending = false;
    this.activeAction = null;
    this.state = {
      faId: '',
      ...EMPTY_SELECTION,
      amountCurrency: 'USD',
      amountText: '',
      noteText: '',
      isLoading: false,
    };
    this.sync();
  }

  private handleResetClick(): void {
    if (!this.isFormDirty() || this.confirmResetPending) {
      this.resetForm();
      return;
    }
    this.confirmResetPending = true;
    this.sync();
  }

  private isFormDirty(): boolean {
    return Boolean(
      this.state.faId.trim() ||
      this.state.noteText.trim() ||
      this.state.amountText.trim() ||
      this.state.client ||
      this.state.critique ||
      this.state.draftRationale ||
      this.state.generatedRationale ||
      this.state.createdProposal
    );
  }

  async submit(): Promise<void> {
    if (this.state.isLoading) {
      return;
    }

    const error = this.validationError();
    if (error) {
      this.state = { ...this.state, error };
      this.sync();
      const errorEl = this.root.querySelector<HTMLElement>('#proposalError');
      if (errorEl && typeof errorEl.scrollIntoView === 'function') {
        errorEl.scrollIntoView({ block: 'nearest' });
      }
      this.focusFirstInvalidField();
      return;
    }

    const seq = ++this.requestSeq;
    this.activeAction = 'submit';
    this.state = { ...this.state, isLoading: true, error: null };
    this.sync();

    try {
      const createdProposal = await createProposal(this.buildPayload());
      if (seq !== this.requestSeq) {
        return;
      }
      this.activeAction = null;
      this.state = { ...this.state, createdProposal, isLoading: false };
    } catch (submitError) {
      if (seq !== this.requestSeq) {
        return;
      }
      this.activeAction = null;
      this.state = { ...this.state, isLoading: false, error: errorText(submitError) };
    }
    this.sync();
  }

  private validationError(): string | null {
    if (this.state.faId.trim().length !== 4) {
      return 'Enter a 4-character FA ID.';
    }
    if (!this.state.client) {
      return 'Select a client.';
    }
    if (this.selectedOpenAccounts().length === 0) {
      return 'Select at least one open account.';
    }
    if (!this.state.risk) {
      return 'Select a risk.';
    }
    if (!this.state.model || this.state.model.securities.length === 0) {
      return 'Select a model.';
    }
    const amount = this.amountNumber();
    if (amount === null || amount <= 0) {
      return 'Enter an amount greater than zero.';
    }
    return null;
  }

  private focusFirstInvalidField(): void {
    let selector = '#proposalAmount';
    if (this.state.faId.trim().length !== 4) {
      selector = '#proposalFaId';
    } else if (!this.state.client) {
      selector = '#proposalClient';
    } else if (this.selectedOpenAccounts().length === 0) {
      selector = 'input[name="proposalAccount"]';
    } else if (!this.state.risk) {
      selector = '#proposalRisk';
    } else if (!this.state.model || this.state.model.securities.length === 0) {
      selector = '#proposalModel';
    }
    const target = this.root.querySelector<HTMLElement>(selector);
    if (target) {
      target.setAttribute('aria-invalid', 'true');
      target.setAttribute('aria-describedby', 'proposalError');
      if (typeof target.focus === 'function') {
        target.focus();
      }
    }
  }

  private amountNumber(): number | null {
    const text = stripAmountFormatting(this.state.amountText).trim();
    if (!text) {
      return null;
    }
    const value = Number(text);
    if (!Number.isFinite(value)) {
      return null;
    }
    return value;
  }

  private selectedOpenAccounts(): readonly AccountPayload[] {
    const selected = new Set(this.state.selectedAccountIds);
    return this.state.accounts.filter((account) => selected.has(account.id) && isOpenAccount(account));
  }

  private buildPayload(): CreateProposalPayload {
    const client = this.state.client;
    const risk = this.state.risk;
    const model = this.state.model;
    const amount = this.amountNumber();
    if (!client || !risk || !model || amount === null) {
      throw new Error('Proposal is incomplete.');
    }

    return {
      client: { id: client.id, name: client.name },
      accounts: this.selectedOpenAccounts().map((account) => ({ id: account.id, status: account.status })),
      risk: { id: risk.id, name: risk.name },
      securities: model.securities.map((security) => ({
        id: security.id,
        ticker: security.ticker,
        cusip: security.cusip,
        isin: security.isin,
      })),
      amount: { currency: 'USD', value: amount },
    };
  }

  private buildCritiquePayload() {
    return {
      faId: this.state.faId.trim() || null,
      clientId: this.state.client?.id ?? null,
      clientName: this.state.client?.name ?? null,
      accountIds: this.selectedOpenAccounts().map((account) => account.id),
      riskId: this.state.risk?.id ?? null,
      riskName: this.state.risk?.name ?? null,
      modelId: this.state.model?.id ?? null,
      currency: 'USD',
      amount: this.amountNumber(),
      note: this.state.noteText.trim() || null,
    };
  }

  private async applyDraft(draft: ProposalDraftResponse, seq: number): Promise<void> {
    const draftedFaId = (draft.faId ?? '').trim();
    const faId = draftedFaId || this.state.faId.trim();
    const amountText = draft.amount != null && Number.isFinite(draft.amount)
      ? String(draft.amount)
      : this.state.amountText;

    this.state = {
      ...this.state,
      ...EMPTY_SELECTION,
      faId,
      amountCurrency: 'USD',
      amountText,
      noteText: this.state.noteText,
      draftRationale: draft.rationale?.trim() || null,
      isLoading: faId.length === 4,
      error: null,
    };
    this.sync();

    if (faId.length !== 4) {
      this.state = { ...this.state, isLoading: false };
      this.sync();
      return;
    }

    try {
      const clients = await fetchClients(faId);
      if (seq !== this.requestSeq) {
        return;
      }

      const client = matchClient(clients, draft.clientId, draft.clientName);
      this.state = { ...this.state, clients, client, isLoading: client !== null, error: null };
      this.sync();

      if (!client) {
        this.state = { ...this.state, isLoading: false };
        this.sync();
        return;
      }

      const [accounts, risks] = await Promise.all([
        fetchAccounts(client),
        fetchRisks(client),
      ]);
      if (seq !== this.requestSeq) {
        return;
      }

      const selectedAccountIds = matchAccountIds(accounts, draft.accountIds);
      const risk = matchRisk(risks, draft.riskId, draft.riskName);
      this.state = {
        ...this.state,
        accounts,
        risks,
        selectedAccountIds,
        risk,
        isLoading: risk !== null,
        error: null,
      };
      this.sync();

      if (!risk) {
        this.state = { ...this.state, isLoading: false };
        this.sync();
        return;
      }

      const models = await fetchModels(risk);
      if (seq !== this.requestSeq) {
        return;
      }
      const model = matchModel(models, draft.modelId);
      this.state = { ...this.state, models, model, isLoading: false, error: null };
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = { ...this.state, isLoading: false, error: errorText(error) };
    }
    this.sync();
  }

  private renderShell(): void {
    this.root.innerHTML = `
      <div class="proposal-panel__header">
        <h2>Proposal builder</h2>
        <button id="proposalDrawerClose" class="button button--secondary proposal-drawer-close" type="button" aria-label="Close proposal builder">Close</button>
      </div>
      <p class="proposal-panel__hint">Create a proposal with this form. Chat stays open for questions.</p>
      <p id="proposalStatus" class="proposal-form__status" role="status" aria-live="polite" hidden></p>
      <section class="proposal-section" aria-labelledby="proposalAiSectionTitle">
        <h3 id="proposalAiSectionTitle" class="proposal-section__title">AI Quick Draft</h3>
        <div class="proposal-form__ai">
          <label for="proposalNote">AI note</label>
          <textarea id="proposalNote" name="note" maxlength="2000" placeholder="Draft $50k moderate proposal for FA01 Client One"></textarea>
          <div class="proposal-form__ai-actions">
            <button id="proposalFillAi" class="button button--secondary" type="button">Fill form with AI</button>
          </div>
          <p id="proposalAiHint" class="proposal-form__empty" hidden>Select an advisor in the sidebar to enable AI helpers.</p>
        </div>
      </section>
      <form id="proposalForm" class="proposal-form" novalidate>
        <section class="proposal-section" aria-labelledby="proposalDetailsSectionTitle">
          <h3 id="proposalDetailsSectionTitle" class="proposal-section__title">Proposal Details</h3>
          <label for="proposalFaId">FA ID</label>
          <input id="proposalFaId" name="faId" type="text" maxlength="4" autocomplete="off" list="proposalFaIdList" placeholder="e.g. FA01" />
          <datalist id="proposalFaIdList">
            <option value="FA01"></option>
            <option value="FA02"></option>
          </datalist>

          <label for="proposalClient">Client</label>
          <select id="proposalClient" name="client"></select>

          <fieldset class="proposal-form__accounts">
            <legend>Accounts</legend>
            <div id="proposalAccounts"></div>
          </fieldset>

          <label for="proposalRisk">Risk</label>
          <select id="proposalRisk" name="risk"></select>

          <label for="proposalModel">Model</label>
          <select id="proposalModel" name="model"></select>

          <label for="proposalAmount">Amount (USD)</label>
          <input id="proposalAmount" name="amount" type="text" inputmode="decimal" autocomplete="off" placeholder="$0.00" />
        </section>

        <section class="proposal-section" aria-labelledby="proposalReviewSectionTitle">
          <h3 id="proposalReviewSectionTitle" class="proposal-section__title">Review &amp; Submit</h3>
          <div class="proposal-form__review">
            <div class="proposal-form__ai-actions">
              <button id="proposalChallenge" class="button button--secondary" type="button">Challenge this proposal</button>
              <button id="proposalRationaleBtn" class="button button--secondary" type="button">Generate rationale</button>
            </div>
            <div id="proposalCritique" class="proposal-form__critique"></div>
            <div id="proposalRationale" class="proposal-form__rationale"></div>
          </div>

          <p id="proposalError" class="proposal-form__error" role="alert"></p>
          <p id="proposalResult" class="proposal-form__result" role="status" aria-live="polite"></p>

          <div class="proposal-form__actions">
            <button id="proposalSubmit" class="button button--primary" type="submit">Create proposal</button>
            <button id="proposalReset" class="button button--secondary" type="button">Reset</button>
          </div>
        </section>
      </form>
    `;

    this.root.addEventListener('input', (event) => {
      this.onFieldEvent(event);
    });
    this.root.addEventListener('change', (event) => {
      this.onFieldEvent(event);
    });
    const form = this.root.querySelector<HTMLFormElement>('#proposalForm');
    form?.addEventListener('submit', (event) => {
      event.preventDefault();
      void this.submit();
    });
    this.root.querySelector('#proposalFillAi')?.addEventListener('click', () => {
      void this.fillFromNote();
    });
    this.root.querySelector('#proposalChallenge')?.addEventListener('click', () => {
      void this.challengeProposal();
    });
    this.root.querySelector('#proposalRationaleBtn')?.addEventListener('click', () => {
      void this.generateRationale();
    });
    this.root.querySelector('#proposalReset')?.addEventListener('click', () => {
      this.handleResetClick();
    });
    this.formReady = true;
  }

  private onFieldEvent(event: Event): void {
    const target = event.target;
    if (!(target instanceof HTMLElement)) {
      return;
    }
    this.confirmResetPending = false;

    if (target.id === 'proposalNote' && target instanceof HTMLTextAreaElement && event.type === 'input') {
      this.setNoteText(target.value);
      return;
    }
    if (target.id === 'proposalFaId' && target instanceof HTMLInputElement && event.type === 'input') {
      void this.setFaId(target.value);
      return;
    }
    if (target.id === 'proposalClient' && target instanceof HTMLSelectElement && event.type === 'change') {
      void this.selectClient(target.value);
      return;
    }
    if (target.id === 'proposalRisk' && target instanceof HTMLSelectElement && event.type === 'change') {
      void this.selectRisk(target.value);
      return;
    }
    if (target.id === 'proposalModel' && target instanceof HTMLSelectElement && event.type === 'change') {
      this.selectModel(target.value);
      return;
    }
    if (target.id === 'proposalAmount' && target instanceof HTMLInputElement && event.type === 'input') {
      const selectionStart = target.selectionStart;
      const digitsBeforeCaret =
        selectionStart === null
          ? null
          : target.value.slice(0, selectionStart).replace(/[^0-9.]/g, '').length;
      const formatted = formatUsdAmount(target.value);
      if (target.value !== formatted) {
        target.value = formatted;
        if (digitsBeforeCaret !== null && typeof target.setSelectionRange === 'function') {
          const nextCaret = caretOffsetForDigitCount(formatted, digitsBeforeCaret);
          target.setSelectionRange(nextCaret, nextCaret);
        }
      }
      this.setAmountText(stripAmountFormatting(formatted));
      return;
    }
    if (target instanceof HTMLInputElement && target.name === 'proposalAccount' && event.type === 'change') {
      this.toggleAccount(target.value, target.checked);
    }
  }

  private sync(): void {
    if (!this.formReady) {
      return;
    }

    const note = this.root.querySelector<HTMLTextAreaElement>('#proposalNote');
    if (note && document.activeElement !== note) {
      note.value = this.state.noteText;
    }

    const faInput = this.requiredInput('#proposalFaId');
    if (document.activeElement !== faInput) {
      faInput.value = this.state.faId;
    }

    this.fillSelect('#proposalClient', this.state.clients.map((client) => ({
      value: client.id,
      label: client.name,
    })), this.state.client?.id ?? '', 'Select a client');

    this.fillSelect('#proposalRisk', this.state.risks.map((risk) => ({
      value: risk.id,
      label: risk.name,
    })), this.state.risk?.id ?? '', 'Select a risk');

    this.fillSelect('#proposalModel', this.state.models.map((model) => ({
      value: model.id,
      label: modelLabel(model),
    })), this.state.model?.id ?? '', 'Select a model');

    const accounts = this.requiredElement('#proposalAccounts');
    accounts.innerHTML = '';
    if (this.state.accounts.length === 0) {
      const emptyAccounts = document.createElement('p');
      emptyAccounts.className = 'proposal-form__empty';
      emptyAccounts.textContent = 'Select a client to load accounts.';
      accounts.appendChild(emptyAccounts);
    } else {
      const selected = new Set(this.state.selectedAccountIds);
      this.state.accounts.forEach((account) => {
        const label = document.createElement('label');
        label.className = 'proposal-form__account';
        const box = document.createElement('input');
        box.type = 'checkbox';
        box.name = 'proposalAccount';
        box.value = account.id;
        box.checked = isOpenAccount(account) && selected.has(account.id);
        box.disabled = !isOpenAccount(account) || this.state.isLoading;
        label.appendChild(box);
        label.append(` ${account.id} (${account.status})`);
        accounts.appendChild(label);
      });
    }

    const amount = this.requiredInput('#proposalAmount');
    if (document.activeElement !== amount) {
      amount.value = formatUsdAmount(this.state.amountText);
    }

    const error = this.requiredElement('#proposalError');
    error.textContent = this.state.error ?? '';
    if (!this.state.error) {
      this.root.querySelectorAll('[aria-invalid="true"]').forEach((field) => {
        field.removeAttribute('aria-invalid');
        field.removeAttribute('aria-describedby');
      });
    }
    const result = this.requiredElement('#proposalResult');
    const created = this.state.createdProposal;
    result.textContent = created ? `Proposal ${created.id} is ${created.status}.` : '';

    const rationale = this.root.querySelector<HTMLElement>('#proposalRationale');
    if (rationale) {
      renderRationale(rationale, this.state.draftRationale, this.state.generatedRationale);
    }
    const critique = this.root.querySelector<HTMLElement>('#proposalCritique');
    if (critique) {
      renderCritique(critique, this.state.critique);
    }

    this.root.setAttribute('aria-busy', String(this.state.isLoading));
    const status = this.root.querySelector<HTMLElement>('#proposalStatus');
    if (status) {
      const faTrimmed = this.state.faId.trim();
      if (this.state.isLoading) {
        status.hidden = false;
        status.innerHTML = '<span class="spinner" aria-hidden="true"></span><span>Working…</span>';
      } else if (faTrimmed.length === 4 && !this.state.error && this.state.clients.length === 0) {
        status.hidden = false;
        status.textContent = `No clients found for FA ID "${faTrimmed}".`;
      } else {
        status.hidden = true;
        status.textContent = '';
      }
    }

    const hasUser = Boolean(this.options.getUserId());
    const hasNote = Boolean(this.state.noteText.trim());
    const hasProposalContext = Boolean(
      this.state.client || this.state.model || this.state.amountText.trim() || hasNote
    );

    const submit = this.root.querySelector<HTMLButtonElement>('#proposalSubmit');
    if (submit) {
      submit.disabled = this.state.isLoading;
      submit.textContent = this.state.isLoading && this.activeAction === 'submit'
        ? 'Creating…'
        : 'Create proposal';
    }
    const resetBtn = this.root.querySelector<HTMLButtonElement>('#proposalReset');
    if (resetBtn) {
      resetBtn.disabled = this.state.isLoading;
      if (this.confirmResetPending) {
        resetBtn.textContent = 'Confirm reset?';
        resetBtn.setAttribute('aria-label', 'Click again to confirm resetting the proposal form');
      } else {
        resetBtn.textContent = 'Reset';
        resetBtn.removeAttribute('aria-label');
      }
    }
    const aiHint = this.root.querySelector<HTMLElement>('#proposalAiHint');
    if (aiHint) {
      aiHint.hidden = hasUser;
    }
    const fillAi = this.root.querySelector<HTMLButtonElement>('#proposalFillAi');
    if (fillAi) {
      fillAi.disabled = this.state.isLoading || !hasUser || !hasNote;
      fillAi.textContent = this.state.isLoading && this.activeAction === 'fill'
        ? 'Filling…'
        : 'Fill form with AI';
    }
    const challenge = this.root.querySelector<HTMLButtonElement>('#proposalChallenge');
    if (challenge) {
      challenge.disabled = this.state.isLoading || !hasUser || !hasProposalContext;
      challenge.textContent = this.state.isLoading && this.activeAction === 'challenge'
        ? 'Challenging…'
        : 'Challenge this proposal';
    }
    const rationaleBtn = this.root.querySelector<HTMLButtonElement>('#proposalRationaleBtn');
    if (rationaleBtn) {
      rationaleBtn.disabled = this.state.isLoading || !hasUser || !hasProposalContext;
      rationaleBtn.textContent = this.state.isLoading && this.activeAction === 'rationale'
        ? 'Generating…'
        : 'Generate rationale';
    }
    if (note) {
      note.disabled = this.state.isLoading;
    }
    this.requiredSelect('#proposalClient').disabled = this.state.isLoading || this.state.clients.length === 0;
    this.requiredSelect('#proposalRisk').disabled = this.state.isLoading || this.state.risks.length === 0;
    this.requiredSelect('#proposalModel').disabled = this.state.isLoading || this.state.models.length === 0;
    faInput.disabled = false;
  }

  private fillSelect(
    selector: string,
    options: readonly { value: string; label: string }[],
    selected: string,
    placeholder: string
  ): void {
    const select = this.requiredSelect(selector);
    select.innerHTML = '';
    const blank = document.createElement('option');
    blank.value = '';
    blank.textContent = placeholder;
    select.appendChild(blank);
    options.forEach((option) => {
      const element = document.createElement('option');
      element.value = option.value;
      element.textContent = option.label;
      select.appendChild(element);
    });
    select.value = selected;
  }

  private requiredElement(selector: string): HTMLElement {
    const element = this.root.querySelector<HTMLElement>(selector);
    if (!element) {
      throw new Error(`Required element not found: ${selector}`);
    }
    return element;
  }

  private requiredInput(selector: string): HTMLInputElement {
    const element = this.root.querySelector<HTMLInputElement>(selector);
    if (!element) {
      throw new Error(`Required element not found: ${selector}`);
    }
    return element;
  }

  private requiredSelect(selector: string): HTMLSelectElement {
    const element = this.root.querySelector<HTMLSelectElement>(selector);
    if (!element) {
      throw new Error(`Required element not found: ${selector}`);
    }
    return element;
  }
}

function isOpenAccount(account: AccountPayload): boolean {
  return account.status === 'OPEN';
}

function modelLabel(model: ModelPayload): string {
  const tickers = model.securities
    .map((security) => security.ticker.trim())
    .filter((ticker) => ticker.length > 0);
  if (tickers.length === 0) {
    return model.id;
  }
  return `${model.id} (${tickers.join(', ')})`;
}

function errorText(error: unknown): string {
  if (error instanceof Error && error.message) {
    return error.message;
  }
  return 'Request failed.';
}

function matchClient(
  clients: readonly ClientPayload[],
  clientId: string | null | undefined,
  clientName: string | null | undefined
): ClientPayload | null {
  const id = clientId?.trim();
  if (id) {
    const byId = clients.find((client) => client.id === id);
    if (byId) {
      return byId;
    }
  }
  const name = clientName?.trim().toLowerCase();
  if (!name) {
    return null;
  }
  return clients.find((client) => client.name.trim().toLowerCase() === name) ?? null;
}

function matchAccountIds(
  accounts: readonly AccountPayload[],
  accountIds: readonly string[] | null | undefined
): readonly string[] {
  const open = accounts.filter((account) => isOpenAccount(account));
  if (!accountIds || accountIds.length === 0) {
    return open.map((account) => account.id);
  }
  const wanted = new Set(accountIds.map((id) => id.trim()).filter(Boolean));
  const matched = open.filter((account) => wanted.has(account.id)).map((account) => account.id);
  return matched.length > 0 ? matched : open.map((account) => account.id);
}

function matchRisk(
  risks: readonly RiskPayload[],
  riskId: string | null | undefined,
  riskName: string | null | undefined
): RiskPayload | null {
  const id = riskId?.trim();
  if (id) {
    const byId = risks.find((risk) => risk.id === id);
    if (byId) {
      return byId;
    }
  }
  const name = riskName?.trim().toLowerCase();
  if (!name) {
    return null;
  }
  return risks.find((risk) => risk.name.trim().toLowerCase() === name) ?? null;
}

function matchModel(
  models: readonly ModelPayload[],
  modelId: string | null | undefined
): ModelPayload | null {
  const id = modelId?.trim();
  if (!id) {
    return null;
  }
  return models.find((model) => model.id === id) ?? null;
}

function renderCritique(
  container: HTMLElement,
  critique: ProposalCritiqueResponse | null
): void {
  container.replaceChildren();
  if (!critique) {
    return;
  }

  const groups: ReadonlyArray<{ title: string; items: readonly string[] }> = [
    { title: 'Strengths', items: critique.strengths?.filter(Boolean) ?? [] },
    { title: 'Risks', items: critique.risks?.filter(Boolean) ?? [] },
    { title: 'Client questions', items: critique.clientQuestions?.filter(Boolean) ?? [] },
  ];

  groups.forEach((group) => {
    if (!group.items.length) {
      return;
    }
    const section = document.createElement('div');
    section.className = 'proposal-review-group';

    const heading = document.createElement('h4');
    heading.className = 'proposal-review-group__title';
    heading.textContent = group.title;
    section.appendChild(heading);

    const list = document.createElement('ul');
    list.className = 'proposal-review-group__list';
    group.items.forEach((item) => {
      const li = document.createElement('li');
      li.textContent = item;
      list.appendChild(li);
    });
    section.appendChild(list);
    container.appendChild(section);
  });
}

function renderRationale(
  container: HTMLElement,
  draftRationale: string | null,
  generated: ProposalRationaleResponse | null
): void {
  container.replaceChildren();

  if (generated?.rationale) {
    const body = document.createElement('p');
    body.className = 'proposal-rationale__body';
    body.textContent = generated.rationale;
    container.appendChild(body);

    const meta = document.createElement('div');
    meta.className = 'proposal-rationale__meta';

    const statusBadge = document.createElement('span');
    const isPass = generated.evaluationStatus.trim().toUpperCase() === 'PASS';
    statusBadge.className = isPass
      ? 'proposal-badge proposal-badge--pass'
      : 'proposal-badge proposal-badge--warn';
    statusBadge.textContent = `Evaluation: ${generated.evaluationStatus}`;
    meta.appendChild(statusBadge);

    if (generated.revised) {
      const revisedBadge = document.createElement('span');
      revisedBadge.className = 'proposal-badge proposal-badge--neutral';
      revisedBadge.textContent = 'Revised once';
      meta.appendChild(revisedBadge);
    }

    meta.appendChild(createCopyButton(generated.rationale, 'Copy rationale'));
    container.appendChild(meta);

    if (generated.feedback) {
      const feedback = document.createElement('p');
      feedback.className = 'proposal-rationale__feedback';
      feedback.textContent = `Feedback: ${generated.feedback}`;
      container.appendChild(feedback);
    }
    return;
  }

  if (draftRationale) {
    const body = document.createElement('p');
    body.className = 'proposal-rationale__body';
    body.textContent = draftRationale;
    container.appendChild(body);

    const meta = document.createElement('div');
    meta.className = 'proposal-rationale__meta';
    meta.appendChild(createCopyButton(draftRationale, 'Copy rationale'));
    container.appendChild(meta);
  }
}

function createCopyButton(text: string, ariaLabel: string): HTMLButtonElement {
  const button = document.createElement('button');
  button.type = 'button';
  button.className = 'button button--secondary proposal-copy-btn';
  button.textContent = 'Copy';
  button.setAttribute('aria-label', ariaLabel);
  button.addEventListener('click', () => {
    void navigator.clipboard?.writeText(text);
    button.textContent = 'Copied';
    window.setTimeout(() => {
      button.textContent = 'Copy';
    }, 1500);
  });
  return button;
}

export function stripAmountFormatting(raw: string): string {
  return raw.replace(/[$'\s]/g, '');
}

export function formatUsdAmount(raw: string): string {
  const cleaned = raw.replace(/[^0-9.]/g, '');
  if (!cleaned) {
    return '';
  }

  const dotIndex = cleaned.indexOf('.');
  const hasDot = dotIndex >= 0;
  const rawInt = hasDot ? cleaned.slice(0, dotIndex) : cleaned;
  const rawDec = hasDot ? cleaned.slice(dotIndex + 1).replace(/\./g, '') : '';

  const normalizedInt = rawInt.replace(/^0+(?=\d)/, '') || '0';
  const groupedInt = normalizedInt.replace(/\B(?=(\d{3})+(?!\d))/g, ' ');
  return hasDot ? `$${groupedInt}.${rawDec}` : `$${groupedInt}`;
}

function caretOffsetForDigitCount(formatted: string, digitCount: number): number {
  if (digitCount <= 0) {
    return formatted.startsWith('$') ? 1 : 0;
  }
  let seen = 0;
  for (let i = 0; i < formatted.length; i += 1) {
    if (/[0-9.]/.test(formatted[i] ?? '')) {
      seen += 1;
      if (seen >= digitCount) {
        return i + 1;
      }
    }
  }
  return formatted.length;
}
