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

  setAmountCurrency(amountCurrency: string): void {
    this.state = {
      ...this.state,
      amountCurrency,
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
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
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
    this.state = { ...this.state, isLoading: true, error: null };
    this.sync();

    try {
      const critique = await critiqueProposal(userId, this.buildCritiquePayload());
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = { ...this.state, critique, isLoading: false, error: null };
    } catch (error) {
      if (seq !== this.requestSeq) {
        return;
      }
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
    this.state = { ...this.state, isLoading: true, error: null };
    this.sync();

    try {
      const generatedRationale = await generateProposalRationale(userId, this.buildCritiquePayload());
      if (seq !== this.requestSeq) {
        return;
      }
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
      this.state = { ...this.state, isLoading: false, error: errorText(error) };
    }
    this.sync();
  }

  async submit(): Promise<void> {
    if (this.state.isLoading) {
      return;
    }

    const error = this.validationError();
    if (error) {
      this.state = { ...this.state, error };
      this.sync();
      return;
    }

    const seq = ++this.requestSeq;
    this.state = { ...this.state, isLoading: true, error: null };
    this.sync();

    try {
      const createdProposal = await createProposal(this.buildPayload());
      if (seq !== this.requestSeq) {
        return;
      }
      this.state = { ...this.state, createdProposal, isLoading: false };
    } catch (submitError) {
      if (seq !== this.requestSeq) {
        return;
      }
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
    if (!this.state.amountCurrency.trim()) {
      return 'Enter a currency.';
    }
    const amount = this.amountNumber();
    if (amount === null || amount <= 0) {
      return 'Enter an amount greater than zero.';
    }
    return null;
  }

  private amountNumber(): number | null {
    const text = this.state.amountText.trim();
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
      amount: { currency: this.state.amountCurrency.trim(), value: amount },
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
      currency: this.state.amountCurrency.trim() || null,
      amount: this.amountNumber(),
      note: this.state.noteText.trim() || null,
    };
  }

  private async applyDraft(draft: ProposalDraftResponse, seq: number): Promise<void> {
    const draftedFaId = (draft.faId ?? '').trim();
    const faId = draftedFaId || this.state.faId.trim();
    const currency = ((draft.currency ?? this.state.amountCurrency).trim() || 'USD').toUpperCase();
    const amountText = draft.amount != null && Number.isFinite(draft.amount)
      ? String(draft.amount)
      : this.state.amountText;

    this.state = {
      ...this.state,
      ...EMPTY_SELECTION,
      faId,
      amountCurrency: currency,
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
      <h2>Proposal builder</h2>
      <p class="proposal-panel__hint">Create a proposal with this form. Chat stays open for questions.</p>
      <div class="proposal-form__ai">
        <label for="proposalNote">AI note</label>
        <textarea id="proposalNote" name="note" maxlength="2000" placeholder="Draft $50k moderate proposal for FA01 Client One"></textarea>
        <div class="proposal-form__ai-actions">
          <button id="proposalFillAi" class="button" type="button">Fill form with AI</button>
          <button id="proposalChallenge" class="button" type="button">Challenge this proposal</button>
          <button id="proposalRationaleBtn" class="button" type="button">Generate rationale</button>
        </div>
        <p id="proposalRationale" class="proposal-form__rationale"></p>
        <div id="proposalCritique" class="proposal-form__critique"></div>
      </div>
      <form id="proposalForm" class="proposal-form" novalidate>
        <label for="proposalFaId">FA ID</label>
        <input id="proposalFaId" name="faId" type="text" maxlength="4" autocomplete="off" />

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

        <label for="proposalCurrency">Currency</label>
        <input id="proposalCurrency" name="currency" type="text" maxlength="3" />

        <label for="proposalAmount">Amount</label>
        <input id="proposalAmount" name="amount" type="number" min="0" step="0.01" />

        <p id="proposalError" class="proposal-form__error" role="alert"></p>
        <p id="proposalResult" class="proposal-form__result"></p>

        <button id="proposalSubmit" class="button button--primary" type="submit">Create proposal</button>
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
    this.formReady = true;
  }

  private onFieldEvent(event: Event): void {
    const target = event.target;
    if (!(target instanceof HTMLElement)) {
      return;
    }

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
    if (target.id === 'proposalCurrency' && target instanceof HTMLInputElement && event.type === 'input') {
      this.setAmountCurrency(target.value);
      return;
    }
    if (target.id === 'proposalAmount' && target instanceof HTMLInputElement && event.type === 'input') {
      this.setAmountText(target.value);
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

    const currency = this.requiredInput('#proposalCurrency');
    if (document.activeElement !== currency) {
      currency.value = this.state.amountCurrency;
    }
    const amount = this.requiredInput('#proposalAmount');
    if (document.activeElement !== amount) {
      amount.value = this.state.amountText;
    }

    const error = this.requiredElement('#proposalError');
    error.textContent = this.state.error ?? '';
    const result = this.requiredElement('#proposalResult');
    const created = this.state.createdProposal;
    result.textContent = created ? `Proposal ${created.id} is ${created.status}.` : '';

    const rationale = this.root.querySelector('#proposalRationale');
    if (rationale) {
      rationale.textContent = formatGeneratedRationale(
        this.state.draftRationale,
        this.state.generatedRationale
      );
    }
    const critique = this.root.querySelector('#proposalCritique');
    if (critique) {
      critique.textContent = formatCritique(this.state.critique);
    }

    const submit = this.root.querySelector<HTMLButtonElement>('#proposalSubmit');
    if (submit) {
      submit.disabled = this.state.isLoading;
    }
    const fillAi = this.root.querySelector<HTMLButtonElement>('#proposalFillAi');
    if (fillAi) {
      fillAi.disabled = this.state.isLoading;
    }
    const challenge = this.root.querySelector<HTMLButtonElement>('#proposalChallenge');
    if (challenge) {
      challenge.disabled = this.state.isLoading;
    }
    const rationaleBtn = this.root.querySelector<HTMLButtonElement>('#proposalRationaleBtn');
    if (rationaleBtn) {
      rationaleBtn.disabled = this.state.isLoading;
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

function formatCritique(critique: ProposalCritiqueResponse | null): string {
  if (!critique) {
    return '';
  }
  const sections: string[] = [];
  const strengths = critique.strengths?.filter(Boolean) ?? [];
  const risks = critique.risks?.filter(Boolean) ?? [];
  const questions = critique.clientQuestions?.filter(Boolean) ?? [];
  if (strengths.length) {
    sections.push(`Strengths:\n- ${strengths.join('\n- ')}`);
  }
  if (risks.length) {
    sections.push(`Risks:\n- ${risks.join('\n- ')}`);
  }
  if (questions.length) {
    sections.push(`Client questions:\n- ${questions.join('\n- ')}`);
  }
  return sections.join('\n\n');
}

function formatGeneratedRationale(
  draftRationale: string | null,
  generated: ProposalRationaleResponse | null
): string {
  if (generated?.rationale) {
    const parts = [generated.rationale, `Evaluation: ${generated.evaluationStatus}`];
    if (generated.revised) {
      parts.push('(revised once)');
    }
    if (generated.feedback) {
      parts.push(`Feedback: ${generated.feedback}`);
    }
    return parts.join('\n');
  }
  return draftRationale ?? '';
}
