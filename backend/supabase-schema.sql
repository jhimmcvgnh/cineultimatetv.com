-- ============================================================================
-- CINE ULTIMATE — SCHEMA SUPABASE (PAGAMENTOS MERCADO PAGO PIX + CONTAS)
-- Isolamento total por usuário (Row Level Security - RLS) e validação automática
-- do mesmo Gmail usado no pagamento PIX de R$ 29,00 para criação da conta no app.
-- ============================================================================

-- 1. Tabela de Pagamentos PIX (Mercado Pago) — Pendentes e Aprovados
create table if not exists public.pix_payments (
  id uuid primary key default gen_random_uuid(),
  mp_payment_id text unique not null,
  email text not null,              -- Gmail informado no modal do PIX (sempre em minúsculas)
  payer_name text not null,
  payer_phone text not null,
  plan_id text not null default 'plano_unico_29',
  amount numeric(10, 2) not null default 29.00,
  status text not null default 'pending' check (status in ('pending', 'approved', 'cancelled', 'rejected', 'expired')),
  qr_code text,
  qr_code_base64 text,
  ticket_url text,
  expires_at timestamptz,
  approved_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_pix_payments_email on public.pix_payments (lower(email));
create index if not exists idx_pix_payments_status on public.pix_payments (status);

-- 2. Tabela de Liberação de Acesso (Entitlements) vinculada ao mesmo Gmail
create table if not exists public.user_entitlements (
  email text primary key,           -- O mesmo Gmail usado no pagamento e no cadastro do app
  user_id uuid references auth.users(id) on delete set null,
  payer_name text,
  payer_phone text,
  plan_id text not null default 'plano_unico_29',
  amount numeric(10, 2) not null default 29.00,
  status text not null default 'pending' check (status in ('pending', 'active', 'revoked')),
  last_mp_payment_id text,
  activated_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 3. Ativar Row Level Security (Privacidade absoluta: nenhum usuário vê dados de outro)
alter table public.pix_payments enable row level security;
alter table public.user_entitlements enable row level security;

-- Usuário autenticado só pode visualizar os próprios pagamentos do seu Gmail
drop policy if exists "Usuarios veem apenas seus proprios pagamentos" on public.pix_payments;
create policy "Usuarios veem apenas seus proprios pagamentos"
  on public.pix_payments
  for select
  to authenticated
  using (lower(email) = lower(auth.jwt() ->> 'email'));

-- Usuário autenticado só pode visualizar a própria assinatura/acesso
drop policy if exists "Usuarios veem apenas seu proprio acesso" on public.user_entitlements;
create policy "Usuarios veem apenas seu proprio acesso"
  on public.user_entitlements
  for select
  to authenticated
  using (
    user_id = auth.uid()
    or lower(email) = lower(auth.jwt() ->> 'email')
  );

-- 4. Trigger para vincular automaticamente a conta criada no app ao pagamento aprovado do mesmo Gmail
create or replace function public.link_user_to_paid_entitlement()
returns trigger
language plpgsql
security definer
as $$
begin
  update public.user_entitlements
  set user_id = new.id,
      updated_at = now()
  where lower(email) = lower(new.email);
  return new;
end;
$$;

drop trigger if exists on_auth_user_created_link_entitlement on auth.users;
create trigger on_auth_user_created_link_entitlement
  after insert on auth.users
  for each row execute procedure public.link_user_to_paid_entitlement();

-- 5. Conceder permissões para os papéis da API Supabase (anon, authenticated, service_role)
grant usage on schema public to postgres, anon, authenticated, service_role;
grant all on all tables in schema public to postgres, anon, authenticated, service_role;
grant all on all sequences in schema public to postgres, anon, authenticated, service_role;
grant all on all routines in schema public to postgres, anon, authenticated, service_role;

alter default privileges in schema public grant all on tables to postgres, anon, authenticated, service_role;
alter default privileges in schema public grant all on sequences to postgres, anon, authenticated, service_role;
alter default privileges in schema public grant all on routines to postgres, anon, authenticated, service_role;


