import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ProposalBuilder, formatUsdAmount, stripAmountFormatting } from '../../src/proposal-builder.js';
import { critiqueProposal, draftProposal, generateProposalRationale } from '../../src/api.js';
import { createProposal, fetchAccounts, fetchClients, fetchModels, fetchRisks } from '../../src/mcp-api.js';

vi.mock('../../src/mcp-api.js', () => ({
  fetchClients: vi.fn(),
  fetchAccounts: vi.fn(),
  fetchRisks: vi.fn(),
  fetchModels: vi.fn(),
  createProposal: vi.fn(),
}));

vi.mock('../../src/api.js', () => ({
  draftProposal: vi.fn(),
  critiqueProposal: vi.fn(),
  generateProposalRationale: vi.fn(),
}));

const mockFetchClients = vi.mocked(fetchClients);
const mockFetchAccounts = vi.mocked(fetchAccounts);
const mockFetchRisks = vi.mocked(fetchRisks);
const mockFetchModels = vi.mocked(fetchModels);
const mockCreateProposal = vi.mocked(createProposal);
const mockDraftProposal = vi.mocked(draftProposal);
const mockCritiqueProposal = vi.mocked(critiqueProposal);
const mockGenerateProposalRationale = vi.mocked(generateProposalRationale);

const client = { id: 'c1', name: 'Client One' };
const otherClient = { id: 'c2', name: 'Client Two' };
const openAccount = { id: 'a1', status: 'OPEN' };
const closedAccount = { id: 'a2', status: 'CLOSED' };
const risk = { id: 'r1', name: 'Moderate' };
const security = { id: 's1', ticker: 'BND', cusip: 'CUSIP', isin: 'ISIN' };
const model = { id: 'm1', securities: [security] };

function deferred<T>(): { promise: Promise<T>; resolve: (value: T) => void; reject: (reason?: unknown) => void } {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

describe('ProposalBuilder', () => {
  let root: HTMLElement;
  let builder: ProposalBuilder;

  beforeEach(() => {
    mockFetchClients.mockReset();
    mockFetchAccounts.mockReset();
    mockFetchRisks.mockReset();
    mockFetchModels.mockReset();
    mockCreateProposal.mockReset();
    mockDraftProposal.mockReset();
    mockCritiqueProposal.mockReset();
    mockGenerateProposalRationale.mockReset();
    root = document.createElement('div');
    document.body.appendChild(root);
    builder = new ProposalBuilder(root, { getUserId: () => 'user-1' });
  });

  it('clears later fields when the FA ID or client changes and ignores a stale load', async () => {
    const first = deferred<typeof client[]>();
    mockFetchClients.mockImplementationOnce(() => first.promise);
    mockFetchClients.mockResolvedValue([otherClient]);

    const pending = builder.setFaId('FA01');
    expect(root.querySelector<HTMLInputElement>('#proposalFaId')!.disabled).toBe(false);
    const next = builder.setFaId('FA02');
    first.resolve([client]);
    await pending;
    await next;

    expect(builder.getState().clients).toEqual([otherClient]);
    expect(builder.getState().client).toBeNull();

    mockFetchAccounts.mockResolvedValue([openAccount, closedAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    await builder.selectClient('c2');
    expect(builder.getState().selectedAccountIds).toEqual(['a1']);
    expect(builder.getState().accounts.find((account) => account.status === 'CLOSED')).toBeTruthy();

    const closedBox = [...root.querySelectorAll<HTMLInputElement>('input[name="proposalAccount"]')]
      .find((input) => input.value === 'a2');
    expect(closedBox?.disabled).toBe(true);
    expect(closedBox?.checked).toBe(false);
    builder.toggleAccount('a2', true);
    expect(builder.getState().selectedAccountIds).toEqual(['a1']);

    const pendingAccount = { id: 'a3', status: 'PENDING' };
    mockFetchAccounts.mockResolvedValue([openAccount, pendingAccount]);
    await builder.selectClient('c2');
    const pendingBox = [...root.querySelectorAll<HTMLInputElement>('input[name="proposalAccount"]')]
      .find((input) => input.value === 'a3');
    expect(pendingBox?.disabled).toBe(true);
    expect(pendingBox?.checked).toBe(false);
    builder.toggleAccount('a3', true);
    expect(builder.getState().selectedAccountIds).toEqual(['a1']);

    await builder.setFaId('FA02');
    expect(builder.getState().client).toBeNull();
    expect(builder.getState().accounts).toEqual([]);
    expect(builder.getState().risk).toBeNull();
    expect(builder.getState().model).toBeNull();
  });

  it('ignores a stale client load', async () => {
    mockFetchClients.mockResolvedValue([client, otherClient]);
    await builder.setFaId('FA01');

    const first = deferred<[typeof openAccount[], typeof risk[]]>();
    mockFetchAccounts.mockImplementationOnce(() => first.promise.then((value) => value[0]));
    mockFetchRisks.mockImplementationOnce(() => first.promise.then((value) => value[1]));
    mockFetchAccounts.mockResolvedValueOnce([openAccount]);
    mockFetchRisks.mockResolvedValueOnce([risk]);

    const pending = builder.selectClient('c1');
    const next = builder.selectClient('c2');
    first.resolve([[closedAccount], []]);
    await pending;
    await next;

    expect(builder.getState().client?.id).toBe('c2');
    expect(builder.getState().selectedAccountIds).toEqual(['a1']);
  });

  it('builds the create payload from open accounts and all model securities', async () => {
    mockFetchClients.mockResolvedValue([client]);
    mockFetchAccounts.mockResolvedValue([openAccount, closedAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    mockFetchModels.mockResolvedValue([model]);
    mockCreateProposal.mockResolvedValue({
      id: 'p1',
      status: 'CREATED',
      client,
      accounts: [openAccount],
      risk,
      securities: [security],
      amount: { currency: 'USD', value: 50000 },
    });

    await builder.setFaId('FA01');
    await builder.selectClient('c1');
    await builder.selectRisk('r1');
    builder.selectModel('m1');
    builder.setAmountText('50000');
    await builder.submit();

    expect(mockCreateProposal).toHaveBeenCalledWith({
      client,
      accounts: [openAccount],
      risk,
      securities: [security],
      amount: { currency: 'USD', value: 50000 },
    });
    expect(builder.getState().createdProposal?.id).toBe('p1');
    expect(root.querySelector('#proposalResult')?.textContent).toContain('p1');
    expect(root.querySelector('#proposalModel')?.textContent).toContain('m1 (BND)');
  });

  it('ignores a second submit while the first request is in flight', async () => {
    mockFetchClients.mockResolvedValue([client]);
    mockFetchAccounts.mockResolvedValue([openAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    mockFetchModels.mockResolvedValue([model]);
    const created = deferred<never>();
    mockCreateProposal.mockImplementationOnce(() => created.promise);

    await builder.setFaId('FA01');
    await builder.selectClient('c1');
    await builder.selectRisk('r1');
    builder.selectModel('m1');
    builder.setAmountText('10');

    const first = builder.submit();
    const second = builder.submit();
    expect(mockCreateProposal).toHaveBeenCalledTimes(1);
    created.reject(new Error('stop'));
    await Promise.allSettled([first, second]);
  });

  it('reports validation errors and keeps the form unsent', async () => {
    await builder.submit();
    expect(builder.getState().error).toBe('Enter a 4-character FA ID.');

    mockFetchClients.mockResolvedValue([client]);
    await builder.setFaId('FA01');
    await builder.submit();
    expect(builder.getState().error).toBe('Select a client.');

    mockFetchAccounts.mockResolvedValue([openAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    await builder.selectClient('c1');
    builder.toggleAccount('a1', false);
    await builder.submit();
    expect(builder.getState().error).toBe('Select at least one open account.');

    builder.toggleAccount('a1', true);
    await builder.submit();
    expect(builder.getState().error).toBe('Select a risk.');

    mockFetchModels.mockResolvedValue([{ id: 'm-empty', securities: [] }]);
    await builder.selectRisk('r1');
    builder.selectModel('m-empty');
    await builder.submit();
    expect(builder.getState().error).toBe('Select a model.');
    expect(root.querySelector<HTMLOptionElement>('#proposalModel option[value="m-empty"]')?.textContent).toBe('m-empty');

    mockFetchModels.mockResolvedValue([model]);
    await builder.selectRisk('r1');
    builder.selectModel('m1');
    builder.setAmountText('0');
    await builder.submit();
    expect(builder.getState().error).toBe('Enter an amount greater than zero.');

    builder.setAmountText('Infinity');
    await builder.submit();
    expect(builder.getState().error).toBe('Enter an amount greater than zero.');
    expect(mockCreateProposal).not.toHaveBeenCalled();
  });

  it('shows a request error and ignores a stale failure', async () => {
    const first = deferred<typeof client[]>();
    mockFetchClients.mockImplementationOnce(() => first.promise);
    mockFetchClients.mockResolvedValueOnce([client]);
    const pending = builder.setFaId('FA01');
    const next = builder.setFaId('FA02');
    first.reject(new Error('stale'));
    await Promise.allSettled([pending, next]);
    expect(builder.getState().clients).toEqual([client]);
    expect(builder.getState().error).toBeNull();

    mockCreateProposal.mockRejectedValueOnce('bad');
    mockFetchAccounts.mockResolvedValue([openAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    mockFetchModels.mockResolvedValue([model]);
    await builder.selectClient('c1');
    await builder.selectRisk('r1');
    builder.selectModel('m1');
    builder.setAmountText('10');
    await builder.submit();
    expect(builder.getState().error).toBe('Request failed.');
  });

  it('records load errors and ignores a stale submit', async () => {
    mockFetchClients.mockRejectedValueOnce(new Error('clients down'));
    await builder.setFaId('FA01');
    expect(builder.getState().error).toBe('clients down');

    await builder.setFaId('FA');
    expect(mockFetchClients).toHaveBeenCalledTimes(1);
    expect(builder.getState().isLoading).toBe(false);

    mockFetchClients.mockResolvedValue([client]);
    mockFetchAccounts.mockRejectedValue(new Error('accounts down'));
    mockFetchRisks.mockResolvedValue([risk]);
    await builder.setFaId('FA01');
    await builder.selectClient('missing');
    expect(builder.getState().client).toBeNull();
    await builder.selectClient('c1');
    expect(builder.getState().error).toBe('accounts down');

    mockFetchAccounts.mockResolvedValue([openAccount]);
    await builder.selectClient('c1');
    await builder.selectRisk('missing');
    expect(builder.getState().risk).toBeNull();
    mockFetchModels.mockRejectedValueOnce(new Error('models down'));
    await builder.selectRisk('r1');
    expect(builder.getState().error).toBe('models down');

    mockFetchModels.mockResolvedValue([model]);
    await builder.selectRisk('r1');
    builder.selectModel('missing');
    expect(builder.getState().model).toBeNull();
    builder.selectModel('m1');
    builder.setAmountText('');
    await builder.submit();
    expect(builder.getState().error).toBe('Enter an amount greater than zero.');
    builder.setAmountText('abc');
    await builder.submit();
    expect(builder.getState().error).toBe('Enter an amount greater than zero.');

    const accountBox = root.querySelector<HTMLInputElement>('input[name="proposalAccount"]')!;
    accountBox.checked = false;
    accountBox.dispatchEvent(new Event('change', { bubbles: true }));
    expect(builder.getState().selectedAccountIds).toEqual([]);

    builder.toggleAccount('a1', true);
    builder.setAmountText('15');
    const pendingCreate = deferred<never>();
    mockCreateProposal.mockImplementationOnce(() => pendingCreate.promise);
    const pendingSubmit = builder.submit();
    const faId = root.querySelector<HTMLInputElement>('#proposalFaId')!;
    faId.focus();
    faId.value = 'FA01';
    faId.dispatchEvent(new Event('input', { bubbles: true }));
    pendingCreate.reject(new Error(''));
    await Promise.allSettled([pendingSubmit]);
    expect(builder.getState().createdProposal).toBeNull();
  });

  it('updates fields from form events', async () => {
    mockFetchClients.mockResolvedValue([client]);
    mockFetchAccounts.mockResolvedValue([openAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    mockFetchModels.mockResolvedValue([model]);
    mockCreateProposal.mockResolvedValue({
      id: 'p2',
      status: 'CREATED',
      client,
      accounts: [openAccount],
      risk,
      securities: [security],
      amount: { currency: 'USD', value: 25 },
    });

    const faId = root.querySelector<HTMLInputElement>('#proposalFaId')!;
    faId.value = 'FA01';
    faId.dispatchEvent(new Event('input', { bubbles: true }));
    await vi.waitFor(() => expect(builder.getState().clients).toEqual([client]));

    const clientSelect = root.querySelector<HTMLSelectElement>('#proposalClient')!;
    clientSelect.value = 'c1';
    clientSelect.dispatchEvent(new Event('change', { bubbles: true }));
    await vi.waitFor(() => expect(builder.getState().risks).toEqual([risk]));

    const riskSelect = root.querySelector<HTMLSelectElement>('#proposalRisk')!;
    riskSelect.value = 'r1';
    riskSelect.dispatchEvent(new Event('change', { bubbles: true }));
    await vi.waitFor(() => expect(builder.getState().models).toEqual([model]));

    const modelSelect = root.querySelector<HTMLSelectElement>('#proposalModel')!;
    modelSelect.value = 'm1';
    modelSelect.dispatchEvent(new Event('change', { bubbles: true }));

    expect(root.querySelector('#proposalCurrency')).toBeNull();
    const amount = root.querySelector<HTMLInputElement>('#proposalAmount')!;
    amount.value = '25';
    amount.dispatchEvent(new Event('input', { bubbles: true }));

    root.querySelector<HTMLFormElement>('#proposalForm')!
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    await vi.waitFor(() => expect(builder.getState().createdProposal?.id).toBe('p2'));
    expect(mockCreateProposal.mock.calls[0]![0].amount).toEqual({ currency: 'USD', value: 25 });
  });

  it('fills the form from an AI draft without submitting a proposal', async () => {
    mockDraftProposal.mockResolvedValue({
      faId: 'FA01',
      clientId: 'c1',
      clientName: 'Client One',
      accountIds: ['a1'],
      riskId: 'r1',
      riskName: 'Moderate',
      modelId: 'm1',
      currency: 'USD',
      amount: 50000,
      rationale: 'Matches the note.',
    });
    mockFetchClients.mockResolvedValue([client]);
    mockFetchAccounts.mockResolvedValue([openAccount, closedAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    mockFetchModels.mockResolvedValue([model]);

    builder.setNoteText('Draft $50k moderate proposal for FA01 Client One');
    await builder.fillFromNote();

    expect(mockDraftProposal).toHaveBeenCalledWith('user-1', 'Draft $50k moderate proposal for FA01 Client One');
    expect(mockCreateProposal).not.toHaveBeenCalled();
    expect(builder.getState().faId).toBe('FA01');
    expect(builder.getState().client).toEqual(client);
    expect(builder.getState().selectedAccountIds).toEqual(['a1']);
    expect(builder.getState().risk).toEqual(risk);
    expect(builder.getState().model).toEqual(model);
    expect(builder.getState().amountText).toBe('50000');
    expect(root.querySelector<HTMLInputElement>('#proposalAmount')?.value).toBe('$50 000');
    expect(builder.getState().draftRationale).toBe('Matches the note.');
  });

  it('shows critique text without creating a proposal', async () => {
    mockCritiqueProposal.mockResolvedValue({
      strengths: ['Diversified holdings'],
      risks: ['Cash drag'],
      clientQuestions: ['Confirm liquidity needs'],
    });

    await builder.challengeProposal();

    expect(mockCritiqueProposal).toHaveBeenCalled();
    expect(mockCreateProposal).not.toHaveBeenCalled();
    expect(builder.getState().critique?.strengths).toEqual(['Diversified holdings']);
    expect(root.querySelector('#proposalCritique')?.textContent).toContain('Diversified holdings');
    expect(root.querySelector('#proposalCritique')?.textContent).toContain('Cash drag');
  });

  it('preserves FA ID, uppercases currency, and leaves unknown models unset', async () => {
    mockFetchClients.mockResolvedValue([client]);
    mockFetchAccounts.mockResolvedValue([openAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    mockFetchModels.mockResolvedValue([model, { id: 'm2', securities: [security] }]);
    await builder.setFaId('FA01');

    mockDraftProposal.mockResolvedValue({
      faId: null,
      clientId: 'c1',
      clientName: null,
      accountIds: ['a1'],
      riskId: 'r1',
      riskName: null,
      modelId: 'unknown-model',
      currency: 'usd',
      amount: 12000,
      rationale: 'Partial draft.',
    });

    builder.setNoteText('Partial note');
    await builder.fillFromNote();

    expect(builder.getState().faId).toBe('FA01');
    expect(builder.getState().amountCurrency).toBe('USD');
    expect(builder.getState().model).toBeNull();
    expect(builder.getState().amountText).toBe('12000');
  });

  it('clears stale critique when the advisor edits a field', async () => {
    mockCritiqueProposal.mockResolvedValue({
      strengths: ['Diversified holdings'],
      risks: ['Cash drag'],
      clientQuestions: ['Confirm liquidity needs'],
    });
    await builder.challengeProposal();
    expect(builder.getState().critique).not.toBeNull();

    builder.setAmountText('75000');

    expect(builder.getState().critique).toBeNull();
    expect(builder.getState().draftRationale).toBeNull();
    expect(root.querySelector('#proposalCritique')?.textContent).toBe('');
  });

  it('generates a revised rationale without creating a proposal', async () => {
    mockGenerateProposalRationale.mockResolvedValue({
      rationale: 'Revised moderate rationale.',
      evaluationStatus: 'PASS',
      feedback: 'Tighten liquidity language.',
      revised: true,
    });

    await builder.generateRationale();

    expect(mockGenerateProposalRationale).toHaveBeenCalled();
    expect(mockCreateProposal).not.toHaveBeenCalled();
    expect(builder.getState().generatedRationale?.rationale).toBe('Revised moderate rationale.');
    expect(builder.getState().draftRationale).toBe('Revised moderate rationale.');
    const rationaleText = root.querySelector('#proposalRationale')?.textContent ?? '';
    expect(rationaleText).toContain('Revised moderate rationale.');
    expect(rationaleText).toContain('Evaluation: PASS');
    expect(rationaleText).toContain('Revised once');
    expect(rationaleText).toContain('Feedback: Tighten liquidity language.');
    expect(root.querySelectorAll('.proposal-section')).toHaveLength(3);
    expect(root.querySelector('.proposal-badge--pass')).not.toBeNull();
  });

  it('requires an advisor before generating a rationale', async () => {
    builder = new ProposalBuilder(root, { getUserId: () => null });

    await builder.generateRationale();

    expect(mockGenerateProposalRationale).not.toHaveBeenCalled();
    expect(builder.getState().error).toBe('Select an advisor before generating a rationale.');
  });

  it('surfaces rationale generation errors', async () => {
    mockGenerateProposalRationale.mockRejectedValue(new Error('Rationale unavailable'));

    await builder.generateRationale();

    expect(builder.getState().error).toBe('Rationale unavailable');
    expect(builder.getState().generatedRationale).toBeNull();
  });

  it('rejects concurrent rationale generation while loading', async () => {
    const pending = deferred<Awaited<ReturnType<typeof generateProposalRationale>>>();
    mockGenerateProposalRationale.mockImplementationOnce(() => pending.promise);

    const first = builder.generateRationale();
    const second = builder.generateRationale();
    pending.resolve({
      rationale: 'Suitable.',
      evaluationStatus: 'PASS',
      feedback: null,
      revised: false,
    });
    await first;
    await second;

    expect(mockGenerateProposalRationale).toHaveBeenCalledTimes(1);
  });

  it('clears stale generated rationale when fields change or AI fill starts', async () => {
    mockGenerateProposalRationale.mockResolvedValue({
      rationale: 'Stale rationale.',
      evaluationStatus: 'PASS',
      feedback: null,
      revised: false,
    });
    await builder.generateRationale();
    expect(builder.getState().generatedRationale).not.toBeNull();

    builder.setAmountText('75000');
    expect(builder.getState().generatedRationale).toBeNull();
    expect(builder.getState().draftRationale).toBeNull();

    mockGenerateProposalRationale.mockResolvedValue({
      rationale: 'Another rationale.',
      evaluationStatus: 'PASS',
      feedback: null,
      revised: false,
    });
    await builder.generateRationale();
    expect(builder.getState().generatedRationale?.rationale).toBe('Another rationale.');

    const pending = deferred<Awaited<ReturnType<typeof draftProposal>>>();
    mockDraftProposal.mockImplementationOnce(() => pending.promise);
    builder.setNoteText('New note');
    const fill = builder.fillFromNote();
    expect(builder.getState().generatedRationale).toBeNull();
    pending.resolve({
      faId: null,
      clientId: null,
      clientName: null,
      accountIds: null,
      riskId: null,
      riskName: null,
      modelId: null,
      currency: null,
      amount: null,
      rationale: null,
    });
    await fill;
  });

  it('rejects concurrent AI fill while loading', async () => {
    const pending = deferred<Awaited<ReturnType<typeof draftProposal>>>();
    mockDraftProposal.mockImplementationOnce(() => pending.promise);

    builder.setNoteText('Draft note');
    const first = builder.fillFromNote();
    const second = builder.fillFromNote();
    pending.resolve({
      faId: null,
      clientId: null,
      clientName: null,
      accountIds: null,
      riskId: null,
      riskName: null,
      modelId: null,
      currency: null,
      amount: null,
      rationale: null,
    });
    await first;
    await second;

    expect(mockDraftProposal).toHaveBeenCalledTimes(1);
  });

  it('always uses USD currency and requires two-step Reset when dirty', () => {
    expect(builder.getState().amountCurrency).toBe('USD');
    expect(root.querySelector('#proposalCurrency')).toBeNull();

    builder.setNoteText('Keep my draft');
    const resetBtn = root.querySelector<HTMLButtonElement>('#proposalReset')!;
    expect(resetBtn.textContent).toBe('Reset');

    resetBtn.click();
    expect(builder.getState().noteText).toBe('Keep my draft');
    expect(resetBtn.textContent).toBe('Confirm reset?');

    resetBtn.click();
    expect(builder.getState().noteText).toBe('');
    expect(resetBtn.textContent).toBe('Reset');
  });

  it('formats USD amounts with space grouping and submits a clean numeric value', async () => {
    expect(formatUsdAmount('')).toBe('');
    expect(formatUsdAmount('456325345')).toBe('$456 325 345');
    expect(formatUsdAmount('1123456.123')).toBe('$1 123 456.123');
    expect(formatUsdAmount('50000.')).toBe('$50 000.');
    expect(formatUsdAmount('.5')).toBe('$0.5');
    expect(formatUsdAmount('abc12.3.4xyz')).toBe('$12.34');
    expect(stripAmountFormatting('$1 123 456.123')).toBe('1123456.123');

    mockFetchClients.mockResolvedValue([client]);
    mockFetchAccounts.mockResolvedValue([openAccount]);
    mockFetchRisks.mockResolvedValue([risk]);
    mockFetchModels.mockResolvedValue([model]);
    mockCreateProposal.mockResolvedValue({
      id: 'p-fmt',
      status: 'CREATED',
      client,
      accounts: [openAccount],
      risk,
      securities: model.securities,
      amount: { currency: 'USD', value: 1123456.123 },
    });

    await builder.setFaId('FA01');
    await builder.selectClient('c1');
    await builder.selectRisk('r1');
    builder.selectModel('m1');

    const amount = root.querySelector<HTMLInputElement>('#proposalAmount')!;
    amount.value = '1123456.123';
    amount.setSelectionRange(11, 11);
    amount.dispatchEvent(new Event('input', { bubbles: true }));

    expect(amount.value).toBe('$1 123 456.123');
    expect(builder.getState().amountText).toBe('1123456.123');

    root.querySelector<HTMLFormElement>('#proposalForm')!
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    await vi.waitFor(() => expect(builder.getState().createdProposal?.id).toBe('p-fmt'));
    expect(mockCreateProposal.mock.calls[0]![0].amount).toEqual({ currency: 'USD', value: 1123456.123 });
  });

  it('shows local busy labels on active builder buttons and copies generated rationale', async () => {
    const fillGate = deferred<Awaited<ReturnType<typeof draftProposal>>>();
    mockDraftProposal.mockImplementationOnce(() => fillGate.promise);
    builder.setNoteText('Draft note');
    const fillPromise = builder.fillFromNote();
    expect(root.querySelector('#proposalFillAi')?.textContent).toBe('Filling…');
    fillGate.resolve({
      faId: null,
      clientId: null,
      clientName: null,
      accountIds: null,
      riskId: null,
      riskName: null,
      modelId: null,
      currency: null,
      amount: null,
      rationale: null,
    });
    await fillPromise;
    expect(root.querySelector('#proposalFillAi')?.textContent).toBe('Fill form with AI');

    const challengeGate = deferred<Awaited<ReturnType<typeof critiqueProposal>>>();
    mockCritiqueProposal.mockImplementationOnce(() => challengeGate.promise);
    const challengePromise = builder.challengeProposal();
    expect(root.querySelector('#proposalChallenge')?.textContent).toBe('Challenging…');
    challengeGate.resolve({ strengths: ['Balanced'], risks: [], clientQuestions: [] });
    await challengePromise;
    expect(root.querySelector('#proposalChallenge')?.textContent).toBe('Challenge this proposal');

    const rationaleGate = deferred<Awaited<ReturnType<typeof generateProposalRationale>>>();
    mockGenerateProposalRationale.mockImplementationOnce(() => rationaleGate.promise);
    const rationalePromise = builder.generateRationale();
    expect(root.querySelector('#proposalRationaleBtn')?.textContent).toBe('Generating…');
    rationaleGate.resolve({
      rationale: 'Aligned with client moderate profile.',
      evaluationStatus: 'PASS',
      feedback: null,
      revised: false,
    });
    await rationalePromise;
    expect(root.querySelector('#proposalRationaleBtn')?.textContent).toBe('Generate rationale');

    const writeText = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue(undefined);
    const copyBtn = root.querySelector<HTMLButtonElement>('.proposal-copy-btn')!;
    copyBtn.click();
    expect(writeText).toHaveBeenCalledWith('Aligned with client moderate profile.');
    expect(copyBtn.textContent).toBe('Copied');
  });
});
