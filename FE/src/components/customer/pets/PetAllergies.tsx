import { Input } from '@/components/ui/input';
import { cn } from '@/lib/utils';
import { ALLERGENS, ALLERGEN_LABEL, type Allergen, type PetAllergy, type PetAllergyInput } from '@/domains/pets/types';

export function AllergyList({ allergies }: { allergies?: PetAllergy[] }) {
  if (!allergies) {
    return <p className="text-sm text-(--ws-ink-2)">Đang tải dị ứng…</p>;
  }
  if (allergies.length === 0) {
    return <p className="text-sm text-(--ws-ink-2)">Chưa khai báo dị ứng</p>;
  }
  return (
    <ul className="flex flex-wrap gap-1.5 text-sm" aria-label="Danh sách dị ứng">
      {allergies.map((a) => (
        <li
          key={a.allergen}
          className="rounded-md border border-(--ws-line) bg-(--ws-raised) px-2.5 py-1 text-xs font-medium text-(--ws-ink)"
        >
          <span>{ALLERGEN_LABEL[a.allergen]}</span>
          {a.note && <span className="font-normal text-(--ws-ink-2)"> — {a.note}</span>}
        </li>
      ))}
    </ul>
  );
}

export function AllergyPicker({
  value,
  onChange,
  disabled = false,
}: {
  value: PetAllergyInput[];
  onChange: (next: PetAllergyInput[]) => void;
  disabled?: boolean;
}) {
  const notes = new Map<Allergen, string>(value.map((item) => [item.allergen, item.note ?? '']));
  const selected = new Set<Allergen>(value.map((item) => item.allergen));

  const toggle = (allergen: Allergen) => {
    const next = new Set(selected);
    if (next.has(allergen)) next.delete(allergen);
    else next.add(allergen);
    onChange(
      ALLERGENS.filter((a) => next.has(a)).map((a) => ({
        allergen: a,
        note: notes.get(a) ?? null,
      })),
    );
  };

  const setNote = (allergen: Allergen, note: string) => {
    onChange(
      ALLERGENS.filter((a) => selected.has(a)).map((a) => ({
        allergen: a,
        note: a === allergen ? note : (notes.get(a) ?? null),
      })),
    );
  };

  const ordered = ALLERGENS.filter((a) => selected.has(a));

  return (
    <div className="space-y-2.5">
      <div className="flex flex-wrap gap-1.5">
        {ALLERGENS.map((allergen) => {
          const pressed = selected.has(allergen);
          return (
            <button
              key={allergen}
              type="button"
              aria-pressed={pressed}
              disabled={disabled}
              onClick={() => toggle(allergen)}
              className={cn(
                'rounded-full border px-3 py-1 text-xs font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50',
                pressed
                  ? 'border-(--ws-accent) bg-(--ws-accent) text-white'
                  : 'border-(--ws-line-strong) bg-(--ws-surface) text-(--ws-ink) hover:bg-(--ws-raised)',
              )}
            >
              {ALLERGEN_LABEL[allergen]}
            </button>
          );
        })}
      </div>
      {ordered.length > 0 && (
        <div className="space-y-1.5">
          {ordered.map((allergen) => (
            <div key={allergen} className="flex items-center gap-2">
              <span className="w-20 shrink-0 text-xs font-medium text-(--ws-ink-2)">{ALLERGEN_LABEL[allergen]}</span>
              <Input
                aria-label={`Ghi chú dị ứng ${ALLERGEN_LABEL[allergen]}`}
                placeholder="Ghi chú ngắn (tùy chọn)"
                maxLength={200}
                disabled={disabled}
                value={notes.get(allergen) ?? ''}
                onChange={(e) => setNote(allergen, e.target.value)}
              />
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

