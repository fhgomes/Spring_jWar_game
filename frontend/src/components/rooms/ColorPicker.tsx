import { useTranslation } from 'react-i18next';
import { Check, Lock } from 'lucide-react';
import { cn } from '@/lib/utils';
import { ARMY_COLORS, armyHex, armyTextHex } from '@/types/game';
import type { ArmyColor } from '@/types/api';

interface Props {
  selectedColor: ArmyColor | null;
  takenColors: ArmyColor[];
  onSelect(color: ArmyColor): void;
  disabled?: boolean;
}

export function ColorPicker({ selectedColor, takenColors, onSelect, disabled }: Props) {
  const { t } = useTranslation();

  return (
    <div className="flex flex-wrap gap-3" role="radiogroup" aria-label={t('room.color_picker_title')}>
      {ARMY_COLORS.map((color) => {
        const isSelected = selectedColor === color;
        const isTaken = takenColors.includes(color) && !isSelected;
        const localizedName = t(`colors.${color}`);

        return (
          <button
            key={color}
            type="button"
            role="radio"
            data-testid={`color-${color}`}
            aria-checked={isSelected}
            aria-label={t('colors.pick_aria', { color: localizedName })}
            disabled={isTaken || disabled}
            onClick={() => onSelect(color)}
            title={isTaken ? t('colors.taken') : localizedName}
            className={cn(
              'relative grid h-12 w-12 place-items-center rounded-full border-2 transition-all',
              'focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white focus-visible:ring-offset-2 focus-visible:ring-offset-table-900',
              isSelected ? 'border-army-white ring-2 ring-army-white' : 'border-table-600',
              isTaken && 'opacity-40',
            )}
            style={{ backgroundColor: armyHex(color), color: armyTextHex(color) }}
          >
            {isSelected && <Check className="h-5 w-5" aria-hidden="true" />}
            {isTaken && <Lock className="h-4 w-4" aria-hidden="true" />}
          </button>
        );
      })}
    </div>
  );
}
