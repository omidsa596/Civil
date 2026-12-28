import React, { useMemo, useState } from 'react';
import { ArrowRight, Archive, Edit3, Plus } from 'lucide-react';
import type { AppState, Project, ProjectStage, ProjectStatus } from '../types/ledger';
import { computeDashboardSummary, createAuditLog, makeId } from '../accounting/engine';
import { formatJalaliDisplay, getTodayJalali, normalizeJalaliDate, toPersianDigits } from '../utils/jalali';
import { formatMoney, parseRialInput, rialToTomanTrunc } from '../utils/money';
import {
  EmptyState,
  FieldLabel,
  MetaRow,
  MoneyTextField,
  PageHeader,
  SectionCard,
  TRANSACTION_KIND_LABELS,
  btnPrimary,
  btnSecondary,
  inputClass,
} from './ui/Primitives';

const STATUS_LABELS: Record<ProjectStatus, string> = {
  ACTIVE: 'فعال',
  PAUSED: 'متوقف',
  COMPLETED: 'تکمیل‌شده',
  ARCHIVED: 'بایگانی',
};

const STAGE_STATUS_LABELS: Record<ProjectStage['status'], string> = {
  PENDING: 'در انتظار',
  IN_PROGRESS: 'در حال اجرا',
  CONCRETED: 'بتن‌ریزی‌شده',
  DELIVERED: 'تحویل‌شده',
};

export const ProjectsView: React.FC<{
  state: AppState;
  selectedProjectId?: string;
  onSelectProject: (id?: string) => void;
  onUpdateState: (updater: (prev: AppState) => AppState) => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}> = ({ state, selectedProjectId, onSelectProject, onUpdateState, onNotify }) => {
  const unit = state.settings.displayUnit;
  const [filterStatus, setFilterStatus] = useState<'ALL' | ProjectStatus>('ALL');
  const [showForm, setShowForm] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);

  const [name, setName] = useState('');
  const [employerName, setEmployerName] = useState('');
  const [location, setLocation] = useState('');
  const [startDate, setStartDate] = useState(getTodayJalali());
  const [endDate, setEndDate] = useState(getTodayJalali());
  const [contractAmountText, setContractAmountText] = useState('');
  const [retentionPercent, setRetentionPercent] = useState(String(state.settings.defaultRetentionPercent));
  const [scopeDescription, setScopeDescription] = useState('');
  const [newStageName, setNewStageName] = useState('');
  const [newStageBudget, setNewStageBudget] = useState('');

  const selectedProject = useMemo(
    () => state.projects.find((p) => p.id === selectedProjectId),
    [state.projects, selectedProjectId]
  );

  const resetForm = () => {
    setEditingId(null);
    setName('');
    setEmployerName('');
    setLocation('');
    setStartDate(getTodayJalali());
    setEndDate(getTodayJalali());
    setContractAmountText('');
    setRetentionPercent(String(state.settings.defaultRetentionPercent));
    setScopeDescription('');
    setShowForm(false);
  };

  const openEdit = (p: Project) => {
    setEditingId(p.id);
    setName(p.name);
    setEmployerName(p.employerName);
    setLocation(p.location);
    setStartDate(p.startDateJalali);
    setEndDate(p.expectedEndDateJalali);
    setContractAmountText(
      String(unit === 'IRT' ? rialToTomanTrunc(p.contractAmountRial) : p.contractAmountRial)
    );
    setRetentionPercent(String(p.retentionPercent));
    setScopeDescription(p.scopeDescription);
    setShowForm(true);
  };

  const handleSaveProject = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !employerName.trim()) {
      onNotify('نام پروژه و نام کارفرما الزامی هستند.', 'error');
      return;
    }
    try {
      const amountRial = parseRialInput(contractAmountText || '0', unit);
      const retPct = Math.max(0, Math.min(100, Number(retentionPercent) || 0));

      onUpdateState((prev) => {
        if (editingId) {
          const updated = prev.projects.map((p) =>
            p.id === editingId
              ? {
                  ...p,
                  name: name.trim(),
                  employerName: employerName.trim(),
                  location: location.trim(),
                  startDateJalali: normalizeJalaliDate(startDate),
                  expectedEndDateJalali: normalizeJalaliDate(endDate),
                  contractAmountRial: amountRial,
                  retentionPercent: retPct,
                  scopeDescription: scopeDescription.trim(),
                }
              : p
          );
          return {
            ...prev,
            projects: updated,
            auditLogs: [
              createAuditLog('UPDATE_PROJECT', 'Project', editingId, `ویرایش پروژه ${name.trim()}`),
              ...prev.auditLogs,
            ],
          };
        }

        const newId = makeId('proj');
        const code = `PRJ-${String(prev.projects.length + 1).padStart(2, '0')}`;
        const defaultStages: ProjectStage[] = [
          { id: makeId('stg'), projectId: newId, name: 'فونداسیون', orderIndex: 1, budgetRial: 0, status: 'PENDING' },
          { id: makeId('stg'), projectId: newId, name: 'طبقه اول', orderIndex: 2, budgetRial: 0, status: 'PENDING' },
          { id: makeId('stg'), projectId: newId, name: 'طبقه دوم', orderIndex: 3, budgetRial: 0, status: 'PENDING' },
          { id: makeId('stg'), projectId: newId, name: 'طبقه سوم', orderIndex: 4, budgetRial: 0, status: 'PENDING' },
        ];
        const created: Project = {
          id: newId,
          code,
          name: name.trim(),
          employerName: employerName.trim(),
          location: location.trim(),
          startDateJalali: normalizeJalaliDate(startDate),
          expectedEndDateJalali: normalizeJalaliDate(endDate),
          status: 'ACTIVE',
          contractAmountRial: amountRial,
          retentionPercent: retPct,
          scopeDescription: scopeDescription.trim(),
          stages: defaultStages,
          createdAt: new Date().toISOString(),
        };
        return {
          ...prev,
          projects: [created, ...prev.projects],
          auditLogs: [
            createAuditLog('CREATE_PROJECT', 'Project', newId, `ایجاد پروژه ${created.name}`),
            ...prev.auditLogs,
          ],
        };
      });

      onNotify(editingId ? 'پروژه با موفقیت ویرایش شد.' : 'پروژه جدید ایجاد شد.');
      resetForm();
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت پروژه', 'error');
    }
  };

  const handleAddStage = (project: Project) => {
    if (!newStageName.trim()) {
      onNotify('نام مرحله اجرایی را وارد کنید.', 'error');
      return;
    }
    try {
      const budgetRial = parseRialInput(newStageBudget || '0', unit);
      onUpdateState((prev) => ({
        ...prev,
        projects: prev.projects.map((p) =>
          p.id === project.id
            ? {
                ...p,
                stages: [
                  ...p.stages,
                  {
                    id: makeId('stg'),
                    projectId: p.id,
                    name: newStageName.trim(),
                    orderIndex: p.stages.length + 1,
                    budgetRial,
                    status: 'PENDING',
                  },
                ],
              }
            : p
        ),
      }));
      setNewStageName('');
      setNewStageBudget('');
      onNotify('مرحله جدید به پروژه اضافه شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در افزودن مرحله', 'error');
    }
  };

  const handleChangeStageStatus = (projectId: string, stageId: string, status: ProjectStage['status']) => {
    onUpdateState((prev) => ({
      ...prev,
      projects: prev.projects.map((p) =>
        p.id === projectId
          ? {
              ...p,
              stages: p.stages.map((s) => (s.id === stageId ? { ...s, status } : s)),
            }
          : p
      ),
    }));
  };

  const handleArchiveToggle = (project: Project) => {
    const nextStatus: ProjectStatus = project.status === 'ARCHIVED' ? 'ACTIVE' : 'ARCHIVED';
    onUpdateState((prev) => ({
      ...prev,
      projects: prev.projects.map((p) => (p.id === project.id ? { ...p, status: nextStatus } : p)),
      auditLogs: [
        createAuditLog(
          'PROJECT_STATUS',
          'Project',
          project.id,
          `تغییر وضعیت پروژه ${project.name} به ${STATUS_LABELS[nextStatus]}`
        ),
        ...prev.auditLogs,
      ],
    }));
    onNotify(`وضعیت پروژه به «${STATUS_LABELS[nextStatus]}» تغییر کرد.`);
  };

  // Detailed project view
  if (selectedProject) {
    const ps = computeDashboardSummary(state, selectedProject.id);
    const projectEntries = state.journalEntries
      .filter(
        (je) =>
          je.projectId === selectedProject.id ||
          je.lines.some((l) => l.projectId === selectedProject.id)
      )
      .sort((a, b) => b.dateJalali.localeCompare(a.dateJalali));
    const projectCrews = state.crews.filter((c) => c.projectId === selectedProject.id);
    const projectPenalties = state.penalties.filter((pen) => pen.projectId === selectedProject.id);

    return (
      <div>
        <PageHeader
          title={selectedProject.name}
          subtitle={`${selectedProject.code} · کارفرما: ${selectedProject.employerName} · ${STATUS_LABELS[selectedProject.status]}`}
          actions={
            <>
              <button type="button" onClick={() => onSelectProject(undefined)} className={btnSecondary}>
                <ArrowRight className="w-4 h-4" />
                بازگشت به فهرست
              </button>
              <button type="button" onClick={() => openEdit(selectedProject)} className={btnSecondary}>
                <Edit3 className="w-4 h-4" />
                ویرایش
              </button>
              <button type="button" onClick={() => handleArchiveToggle(selectedProject)} className={btnSecondary}>
                <Archive className="w-4 h-4" />
                {selectedProject.status === 'ARCHIVED' ? 'فعال‌سازی' : 'بایگانی'}
              </button>
            </>
          }
        />

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 mb-6">
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4">
            <div className="text-xs text-slate-500">مبلغ قرارداد</div>
            <div className="mt-1 text-base font-bold tabular-nums">
              {formatMoney(selectedProject.contractAmountRial, unit)}
            </div>
          </div>
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4">
            <div className="text-xs text-slate-500">درآمد شناسایی‌شده / هزینه</div>
            <div className="mt-1 text-sm font-bold tabular-nums text-emerald-700 dark:text-emerald-400">
              {formatMoney(ps.contractRevenueRial, unit)}
            </div>
            <div className="text-xs text-slate-500 tabular-nums">
              هزینه: {formatMoney(ps.operatingExpensesRial, unit)}
            </div>
          </div>
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4">
            <div className="text-xs text-slate-500">سود (زیان) پروژه</div>
            <div
              className={`mt-1 text-base font-bold tabular-nums ${
                ps.netProfitRial >= 0 ? 'text-emerald-700 dark:text-emerald-400' : 'text-red-700 dark:text-red-400'
              }`}
            >
              {formatMoney(ps.netProfitRial, unit, { signed: true })}
            </div>
          </div>
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4">
            <div className="text-xs text-slate-500">مطالبات / سپرده ({toPersianDigits(selectedProject.retentionPercent)}٪)</div>
            <div className="mt-1 text-sm font-bold tabular-nums text-amber-700 dark:text-amber-400">
              سپرده: {formatMoney(ps.retentionHeldRial, unit)}
            </div>
            <div className="text-xs text-slate-500 tabular-nums">
              طلب جاری: {formatMoney(ps.employerReceivablesRial, unit)}
            </div>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 mb-6">
          <SectionCard title="مراحل اجرایی پروژه" className="lg:col-span-2">
            <div className="divide-y divide-slate-100 dark:divide-slate-800 mb-4">
              {selectedProject.stages.map((st) => (
                <div key={st.id} className="py-2.5 flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <div className="text-sm font-medium text-slate-900 dark:text-slate-100">
                      {toPersianDigits(st.orderIndex)}. {st.name}
                    </div>
                    {st.budgetRial > 0 && (
                      <div className="text-xs text-slate-500">
                        برآورد: {formatMoney(st.budgetRial, unit)}
                      </div>
                    )}
                  </div>
                  <select
                    value={st.status}
                    onChange={(e) =>
                      handleChangeStageStatus(
                        selectedProject.id,
                        st.id,
                        e.target.value as ProjectStage['status']
                      )
                    }
                    className="rounded-lg border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-950 px-2.5 py-1.5 text-xs"
                  >
                    {Object.entries(STAGE_STATUS_LABELS).map(([k, v]) => (
                      <option key={k} value={k}>
                        {v}
                      </option>
                    ))}
                  </select>
                </div>
              ))}
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2 pt-3 border-t border-slate-100 dark:border-slate-800">
              <input
                type="text"
                placeholder="نام مرحله سفارشی (مثلاً خرپشته)"
                value={newStageName}
                onChange={(e) => setNewStageName(e.target.value)}
                className={inputClass}
              />
              <MoneyTextField
                value={newStageBudget}
                onChange={setNewStageBudget}
                unit={unit}
                placeholder="برآورد (اختیاری)"
              />
              <button
                type="button"
                onClick={() => handleAddStage(selectedProject)}
                className={btnSecondary}
              >
                <Plus className="w-4 h-4" />
                افزودن مرحله
              </button>
            </div>
          </SectionCard>

          <SectionCard title="مشخصات و اکیپ مسئول">
            <dl className="space-y-2.5 text-xs">
              <div>
                <dt className="text-slate-500">نشانی / محل پروژه</dt>
                <dd className="text-slate-900 dark:text-slate-100 mt-0.5">
                  {selectedProject.location || 'ثبت نشده'}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">تاریخ شروع / پایان پیش‌بینی‌شده</dt>
                <dd className="text-slate-900 dark:text-slate-100 mt-0.5">
                  {formatJalaliDisplay(selectedProject.startDateJalali)} تا{' '}
                  {formatJalaliDisplay(selectedProject.expectedEndDateJalali)}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">شرح قرارداد</dt>
                <dd className="text-slate-900 dark:text-slate-100 mt-0.5 leading-relaxed">
                  {selectedProject.scopeDescription || '—'}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">اکیپ‌های مسئول</dt>
                <dd className="text-slate-900 dark:text-slate-100 mt-0.5">
                  {projectCrews.length === 0
                    ? 'اکیپی به این پروژه متصل نشده است.'
                    : projectCrews.map((c) => `${c.name} (${c.leaderName})`).join(' · ')}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">تعداد جرایم ثبت‌شده</dt>
                <dd className="text-slate-900 dark:text-slate-100 mt-0.5">
                  {toPersianDigits(projectPenalties.length)} مورد
                </dd>
              </div>
            </dl>
          </SectionCard>
        </div>

        <SectionCard
          title="دفتر مالی و گردش زمانی پروژه"
          subtitle={`${toPersianDigits(projectEntries.length)} سند مرتبط`}
        >
          {projectEntries.length === 0 ? (
            <p className="text-xs text-slate-500 py-6 text-center">
              هنوز سند مالی برای این پروژه ثبت نشده است.
            </p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-slate-200 dark:border-slate-800 text-xs text-slate-500">
                    <th className="py-2 px-2 text-right font-medium">شماره سند</th>
                    <th className="py-2 px-2 text-right font-medium">تاریخ</th>
                    <th className="py-2 px-2 text-right font-medium">نوع</th>
                    <th className="py-2 px-2 text-right font-medium">شرح</th>
                    <th className="py-2 px-2 text-left font-medium">مبلغ</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {projectEntries.map((je) => (
                    <tr key={je.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                      <td className="py-2.5 px-2 font-mono-num text-xs text-slate-600 dark:text-slate-400">
                        {je.entryNumber}
                      </td>
                      <td className="py-2.5 px-2 text-xs whitespace-nowrap">
                        {formatJalaliDisplay(je.dateJalali)}
                      </td>
                      <td className="py-2.5 px-2 text-xs text-slate-600 dark:text-slate-300">
                        {TRANSACTION_KIND_LABELS[je.kind]}
                      </td>
                      <td className="py-2.5 px-2 text-xs text-slate-900 dark:text-slate-100">
                        {je.description}
                      </td>
                      <td className="py-2.5 px-2 text-left text-xs font-semibold tabular-nums whitespace-nowrap">
                        {formatMoney(je.totalDebitRial, unit)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </SectionCard>
      </div>
    );
  }

  const filtered = state.projects.filter((p) =>
    filterStatus === 'ALL' ? true : p.status === filterStatus
  );

  return (
    <div>
      <PageHeader
        title="مدیریت پروژه‌ها"
        subtitle="تعریف، ویرایش، مراحل اجرایی و دفتر مالی مستقل هر پروژه سازه‌ای"
        actions={
          <button
            type="button"
            onClick={() => {
              resetForm();
              setShowForm(true);
            }}
            className={btnPrimary}
          >
            <Plus className="w-4 h-4" />
            پروژه جدید
          </button>
        }
      />

      {showForm && (
        <SectionCard
          title={editingId ? 'ویرایش پروژه' : 'ایجاد پروژه جدید'}
          className="mb-6"
        >
          <form onSubmit={handleSaveProject} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            <FieldLabel label="نام پروژه" required>
              <input
                type="text"
                required
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="مثلاً ساختمان مسکونی بهار"
                className={inputClass}
              />
            </FieldLabel>
            <FieldLabel label="نام کارفرما" required>
              <input
                type="text"
                required
                value={employerName}
                onChange={(e) => setEmployerName(e.target.value)}
                className={inputClass}
              />
            </FieldLabel>
            <FieldLabel label="نشانی / محل">
              <input
                type="text"
                value={location}
                onChange={(e) => setLocation(e.target.value)}
                className={inputClass}
              />
            </FieldLabel>
            <FieldLabel label="تاریخ شروع (شمسی)">
              <input
                type="text"
                dir="ltr"
                value={startDate}
                onChange={(e) => setStartDate(e.target.value)}
                placeholder="1405/01/15"
                className={`${inputClass} font-mono-num text-right`}
              />
            </FieldLabel>
            <FieldLabel label="تاریخ پایان پیش‌بینی‌شده">
              <input
                type="text"
                dir="ltr"
                value={endDate}
                onChange={(e) => setEndDate(e.target.value)}
                placeholder="1405/09/30"
                className={`${inputClass} font-mono-num text-right`}
              />
            </FieldLabel>
            <FieldLabel label={`مبلغ قرارداد (${unit === 'IRT' ? 'تومان' : 'ریال'})`}>
              <MoneyTextField
                value={contractAmountText}
                onChange={setContractAmountText}
                unit={unit}
              />
            </FieldLabel>
            <FieldLabel label="درصد سپرده حسن انجام کار" hint="پیش‌فرض ۱۰٪">
              <input
                type="number"
                min={0}
                max={100}
                step="0.5"
                value={retentionPercent}
                onChange={(e) => setRetentionPercent(e.target.value)}
                className={inputClass}
              />
            </FieldLabel>
            <div className="sm:col-span-2">
              <FieldLabel label="شرح و محدوده قرارداد (مثلاً فقط فونداسیون یا کل سازه)">
                <input
                  type="text"
                  value={scopeDescription}
                  onChange={(e) => setScopeDescription(e.target.value)}
                  className={inputClass}
                />
              </FieldLabel>
            </div>
            <div className="sm:col-span-2 lg:col-span-3 flex items-center gap-2 justify-end">
              <button type="button" onClick={resetForm} className={btnSecondary}>
                انصراف
              </button>
              <button type="submit" className={btnPrimary}>
                ذخیره پروژه
              </button>
            </div>
          </form>
        </SectionCard>
      )}

      <div className="flex flex-wrap items-center gap-1 p-1 bg-slate-200/70 dark:bg-slate-800 rounded-lg w-fit mb-5">
        {(['ALL', 'ACTIVE', 'PAUSED', 'COMPLETED', 'ARCHIVED'] as const).map((s) => (
          <button
            key={s}
            type="button"
            onClick={() => setFilterStatus(s)}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors cursor-pointer whitespace-nowrap ${
              filterStatus === s
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100 shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900'
            }`}
          >
            {s === 'ALL' ? 'همه' : STATUS_LABELS[s]}
          </button>
        ))}
      </div>

      {filtered.length === 0 ? (
        <EmptyState
          title="پروژه‌ای یافت نشد"
          description="برای ثبت صورت‌وضعیت، اکیپ‌ها و هزینه‌های پیمانکاری ابتدا پروژه مورد نظر خود را تعریف کنید."
          action={
            <button type="button" onClick={() => setShowForm(true)} className={btnPrimary}>
              <Plus className="w-4 h-4" />
              ایجاد پروژه جدید
            </button>
          }
        />
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {filtered.map((p) => {
            const ps = computeDashboardSummary(state, p.id);
            return (
              <div
                key={p.id}
                className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-5 flex flex-col justify-between gap-4"
              >
                <div>
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <h3 className="text-base font-bold text-slate-900 dark:text-slate-100 truncate">
                        {p.name}
                      </h3>
                      <MetaRow
                        items={[
                          p.code,
                          p.employerName,
                          STATUS_LABELS[p.status],
                          `${p.stages.length} مرحله`,
                        ]}
                      />
                    </div>
                    <button
                      type="button"
                      onClick={() => openEdit(p)}
                      className="text-xs text-slate-500 hover:text-slate-900 dark:hover:text-slate-100 cursor-pointer shrink-0"
                    >
                      ویرایش
                    </button>
                  </div>
                  <div className="grid grid-cols-3 gap-2 mt-4 pt-3 border-t border-slate-100 dark:border-slate-800 text-xs">
                    <div>
                      <span className="text-slate-500 block">قرارداد</span>
                      <span className="font-semibold tabular-nums">
                        {formatMoney(p.contractAmountRial, unit, { withUnit: false })}
                      </span>
                    </div>
                    <div>
                      <span className="text-slate-500 block">هزینه جاری</span>
                      <span className="font-semibold tabular-nums">
                        {formatMoney(ps.operatingExpensesRial, unit, { withUnit: false })}
                      </span>
                    </div>
                    <div>
                      <span className="text-slate-500 block">سود / زیان</span>
                      <span
                        className={`font-semibold tabular-nums ${
                          ps.netProfitRial >= 0
                            ? 'text-emerald-700 dark:text-emerald-400'
                            : 'text-red-700 dark:text-red-400'
                        }`}
                      >
                        {formatMoney(ps.netProfitRial, unit, { withUnit: false, signed: true })}
                      </span>
                    </div>
                  </div>
                </div>
                <div className="flex items-center justify-between gap-2 pt-2 border-t border-slate-100 dark:border-slate-800">
                  <span className="text-[11px] text-slate-500">
                    سپرده ۱۰٪: {formatMoney(ps.retentionHeldRial, unit)}
                  </span>
                  <button
                    type="button"
                    onClick={() => onSelectProject(p.id)}
                    className={btnSecondary}
                  >
                    دفتر و جزئیات پروژه
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
