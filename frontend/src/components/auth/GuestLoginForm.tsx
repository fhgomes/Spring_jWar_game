import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Label } from '@/components/ui/Label';
import { useAuthStore } from '@/stores/useAuthStore';

const NAME_MIN = 2;
const NAME_MAX = 20;
/** Only the last name typed, to prefill the field; the session itself is the token. */
const LAST_NAME_KEY = 'jwar.guest.name';

function readLastName(): string {
  try {
    return window.localStorage.getItem(LAST_NAME_KEY) ?? '';
  } catch {
    return '';
  }
}

/**
 * Guest entry (contract §1): a name and "Entrar". Navigation to the lobby
 * follows from the auth status change (see `PublicOnlyRoute`).
 */
export function GuestLoginForm() {
  const { t } = useTranslation();
  const signInGuest = useAuthStore((s) => s.signInGuest);
  const [name, setName] = useState(readLastName);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const trimmed = name.trim();
  const valid = trimmed.length >= NAME_MIN && trimmed.length <= NAME_MAX;

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!valid) {
      setError(t('guest.name_invalid'));
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await signInGuest(trimmed);
      try {
        window.localStorage.setItem(LAST_NAME_KEY, trimmed);
      } catch {
        // prefill is a convenience only
      }
    } catch (err) {
      setError(err instanceof Error && err.message ? err.message : t('guest.enter_failed'));
      setSubmitting(false);
    }
  };

  return (
    <form noValidate onSubmit={onSubmit} className="space-y-4">
      <div>
        <Label htmlFor="guest-name" required>
          {t('guest.name_label')}
        </Label>
        <Input
          id="guest-name"
          data-testid="guest-name"
          value={name}
          onChange={(e) => {
            setName(e.target.value);
            setError(null);
          }}
          maxLength={NAME_MAX}
          autoComplete="nickname"
          autoCapitalize="words"
          enterKeyHint="go"
          placeholder={t('guest.name_placeholder')}
          error={!!error}
          aria-describedby="guest-name-help"
          className="h-12 text-base"
        />
        <p
          id="guest-name-help"
          role={error ? 'alert' : undefined}
          className={error ? 'mt-1 text-xs text-red-400' : 'mt-1 text-xs text-table-300'}
        >
          {error ?? t('guest.name_help')}
        </p>
      </div>

      <Button type="submit" data-testid="guest-enter" loading={submitting} fullWidth size="lg">
        {submitting ? t('auth.signing_in') : t('auth.sign_in')}
      </Button>
    </form>
  );
}
