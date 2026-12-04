import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ProposalBuilder } from '../../src/proposal-builder.js';
import { createProposal, fetchAccounts, fetchClients, fetchModels, fetchRisks } from '../../src/mcp-api.js';

vi.mock('../../src/mcp-api.js', () => ({
  fetchClients: vi.fn(),
  fetchAccounts: vi.fn(),
  fetchRisks: vi.fn(),
  fetchModels: vi.fn(),
  createProposal: vi.fn(),
}));

const mockFetchClients = vi.mocked(fetchClients);
const mockFetchAccounts = vi.mocked(fetchAccounts);
const mockFetchRisks = vi.mocked(fetchRisks);
const mockFetchModels = vi.mocked(fetchModels);
const mockCreateProposal = vi.mocked(createProposal);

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
    root = document.createElement('div');
    document.body.appendChild(root);
    builder = new ProposalBuilder(root);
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
    builder.setAmountCurrency('   ');
    await builder.submit();
    expect(builder.getState().error).toBe('Enter a currency.');

    builder.setAmountCurrency('USD');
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

    const currency = root.querySelector<HTMLInputElement>('#proposalCurrency')!;
    currency.value = 'EUR';
    currency.dispatchEvent(new Event('input', { bubbles: true }));
    const amount = root.querySelector<HTMLInputElement>('#proposalAmount')!;
    amount.value = '25';
    amount.dispatchEvent(new Event('input', { bubbles: true }));

    root.querySelector<HTMLFormElement>('#proposalForm')!
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    await vi.waitFor(() => expect(builder.getState().createdProposal?.id).toBe('p2'));
    expect(mockCreateProposal.mock.calls[0]![0].amount).toEqual({ currency: 'EUR', value: 25 });
  });
});
