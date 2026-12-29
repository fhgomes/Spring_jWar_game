import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Plus } from 'lucide-react';
import { Container } from '@/components/ui/Container';
import { Button } from '@/components/ui/Button';
import { RoomList } from '@/components/rooms/RoomList';
import { CreateRoomModal } from '@/components/rooms/CreateRoomModal';
import { ContinueMatches } from '@/components/rooms/ContinueMatches';
import { InstallCard } from '@/components/layout/InstallCard';
import { useRooms } from '@/hooks/useRooms';
import { useAuthStore } from '@/stores/useAuthStore';

export default function LobbyPage() {
  const { t } = useTranslation();
  const currentUser = useAuthStore((s) => s.currentUser);
  const { data: rooms, isLoading, isError } = useRooms();
  const [createOpen, setCreateOpen] = useState(false);

  return (
    <Container className="py-6">
      <InstallCard className="mb-6" />
      {currentUser && <ContinueMatches currentUserId={currentUser.id} />}

      <header className="mb-4 flex items-center justify-between gap-3">
        <div className="min-w-0">
          <h1 className="font-serif text-3xl text-army-white">{t('lobby.title')}</h1>
          <p className="mt-1 text-sm text-table-200">{t('lobby.open_rooms')}</p>
        </div>
        <Button
          data-testid="create-room"
          size="lg"
          className="shrink-0"
          onClick={() => setCreateOpen(true)}
          leftIcon={<Plus className="h-5 w-5" />}
        >
          {t('lobby.create_room')}
        </Button>
      </header>

      {isError && !rooms ? (
        <div className="py-12 text-center text-table-200">{t('lobby.load_error')}</div>
      ) : (
        <RoomList rooms={rooms ?? []} isLoading={isLoading} />
      )}

      <CreateRoomModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        defaultName={
          currentUser ? t('create_room.default_name', { name: currentUser.displayName }) : ''
        }
      />
    </Container>
  );
}
